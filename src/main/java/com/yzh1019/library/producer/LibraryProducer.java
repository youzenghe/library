package com.yzh1019.library.producer;

import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

public final class LibraryProducer {
    public static final int BATCH_SIZE = 250;
    public static final String END_MARKER = "__BATCH_END__";
    private LibraryProducer() {}

    public static void main(String[] args) throws Exception {
        Map<String, String> options = parseOptions(args);
        int batches = Integer.parseInt(options.getOrDefault("batches", "1"));
        long interval = Long.parseLong(options.getOrDefault("interval-ms", "1000"));
        long seed = Long.parseLong(options.getOrDefault("seed", Long.toString(System.currentTimeMillis())));
        String allowHourCrossOption = options.getOrDefault("allow-hour-cross", "false");
        if (!"true".equalsIgnoreCase(allowHourCrossOption) && !"false".equalsIgnoreCase(allowHourCrossOption)) {
            throw new IllegalArgumentException("allow-hour-cross must be true or false");
        }
        boolean allowHourCross = Boolean.parseBoolean(allowHourCrossOption);
        if (batches < 1 || batches > 100 || interval < 0 || interval > 1000) {
            throw new IllegalArgumentException("batches must be 1..100; interval-ms must be 0..1000");
        }
        LibraryGenerator generator = new LibraryGenerator(seed);
        if (options.containsKey("output")) {
            var lines = new java.util.ArrayList<String>();
            for (int batch = 0; batch < batches; batch++) {
                for (int i = 0; i < BATCH_SIZE; i++) lines.add(generator.next().toTsv());
                lines.add(END_MARKER);
            }
            Path output = Path.of(options.get("output"));
            if (output.toAbsolutePath().getParent() != null) Files.createDirectories(output.toAbsolutePath().getParent());
            // Refuse overwrites so generated files do not replace user data accidentally.
            Files.write(output, lines, StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE_NEW);
            System.out.println("Wrote " + batches + " batches to " + output);
            return;
        }
        Properties properties = new Properties();
        properties.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                options.getOrDefault("bootstrap", System.getenv().getOrDefault("LIBRARY_KAFKA_BOOTSTRAP", "192.168.85.128:9092")));
        properties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        properties.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        properties.put(ProducerConfig.ACKS_CONFIG, "all");
        properties.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, "true");
        properties.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, "30000");
        properties.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, "30000");
        try (var producer = new KafkaProducer<String, String>(properties)) {
            for (int batch = 1; batch <= batches; batch++) {
                // Keep each batch away from the hour boundary used by the Hive job unless explicitly allowed.
                var now = ZonedDateTime.now(ZoneId.of("Asia/Shanghai"));
                long remaining = Duration.between(now, now.plusHours(1).withMinute(0).withSecond(0).withNano(0)).toSeconds();
                if (!allowHourCross && remaining < BATCH_SIZE * interval / 1000 + 90) {
                    throw new IllegalStateException(
                            "Too close to the next hour. Wait for the hour change, lower --interval-ms, or pass --allow-hour-cross=true.");
                }
                for (int i = 0; i < BATCH_SIZE; i++) {
                    producer.send(new ProducerRecord<>("library", 0, "data", generator.next().toTsv())).get();
                    if (interval > 0) Thread.sleep(interval);
                }
                producer.send(new ProducerRecord<>("library", 0, "batch", END_MARKER)).get();
                producer.flush();
                System.out.printf("Batch %d/%d: %d records acknowledged, end marker sent.%n", batch, batches, BATCH_SIZE);
            }
        }
    }

    private static Map<String, String> parseOptions(String[] args) {
        var options = new HashMap<String, String>();
        for (String arg : args) {
            int separator = arg.indexOf('=');
            if (!arg.startsWith("--") || separator < 3) throw new IllegalArgumentException("Use --name=value arguments");
            String key = arg.substring(2, separator);
            if (!java.util.Set.of("bootstrap", "batches", "interval-ms", "seed", "output", "allow-hour-cross").contains(key)) {
                throw new IllegalArgumentException("Unknown option: " + key);
            }
            if (options.putIfAbsent(key, arg.substring(separator + 1)) != null) {
                throw new IllegalArgumentException("Duplicate option: " + key);
            }
        }
        return options;
    }
}
