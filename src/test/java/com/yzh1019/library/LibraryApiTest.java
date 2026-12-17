package com.yzh1019.library;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LibraryApiTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test void anonymousCannotReadStatistics() throws Exception {
        mvc.perform(get("/api/statistics/overview")).andExpect(status().isUnauthorized());
    }

    @Test void registrationLoginAndLogoutUseARealSession() throws Exception {
        mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json")
                .content("{\"username\":\"reader_test\",\"password\":\"Read!1234\"}"))
                .andExpect(status().isCreated());
        String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE username=?", String.class, "reader_test");
        assertThat(hash).startsWith("$2").isNotEqualTo("Read!1234");
        mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json")
                .content("{\"username\":\"reader_test\",\"password\":\"Read!1234\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/auth/login").with(csrf()).param("username","reader_test").param("password","wrong"))
                .andExpect(status().isUnauthorized());
        var result = mvc.perform(post("/api/auth/login").with(csrf())
                .param("username","reader_test").param("password","Read!1234"))
                .andExpect(status().isOk()).andReturn();
        var session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("reader_test"));
        mvc.perform(post("/api/auth/logout").session(session).with(csrf())).andExpect(status().isOk());
        assertThat(session.isInvalid()).isTrue();
    }

    @Test void rejectsInvalidRegistrationAndMissingCsrf() throws Exception {
        mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json")
                .content("{\"username\":\"x\",\"password\":\"1\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/register").contentType("application/json")
                .content("{\"username\":\"validuser\",\"password\":\"Read!1234\"}"))
                .andExpect(status().isForbidden());
    }

    @Test void overviewReportsThePublishedSnapshot() throws Exception {
        mvc.perform(get("/api/statistics/overview").with(user("reader")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.stock").value(6))
                .andExpect(jsonPath("$.borrowed").value(4)).andExpect(jsonPath("$.total").value(10))
                .andExpect(jsonPath("$.bookCount").value(2))
                .andExpect(jsonPath("$.borrowRate").value(40))
                .andExpect(jsonPath("$.previousBorrowRate").value(30))
                .andExpect(jsonPath("$.borrowRateDelta").value(10))
                .andExpect(jsonPath("$.borrowRateFormula").isNotEmpty())
                .andExpect(jsonPath("$.meta.ready").value(true))
                .andExpect(jsonPath("$.meta.batchNumber").value(2))
                .andExpect(jsonPath("$.meta.statTime").value("2026-12-17 10:00:00"));
    }

    @Test void rankingsAndCategoriesAreQueryable() throws Exception {
        mvc.perform(get("/api/statistics/ranking").with(user("reader")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].bookName").value("Alpha"))
                .andExpect(jsonPath("$.items[0].borrowedCount").value(4))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.averageBorrowed").value(2));
        mvc.perform(get("/api/statistics/categories").with(user("reader")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(10))
                .andExpect(jsonPath("$.categoryCount").value(6))
                .andExpect(jsonPath("$.otherCategoryCount").value(1))
                .andExpect(jsonPath("$.otherCount").value(1))
                .andExpect(jsonPath("$.items.length()").value(5))
                .andExpect(jsonPath("$.items[0].name").value("Literature"))
                .andExpect(jsonPath("$.items[0].count").value(3))
                .andExpect(jsonPath("$.items[4].name").value("Music"));
        mvc.perform(get("/api/statistics/ranking").param("limit","100").with(user("reader")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/statistics/ranking").param("limit","0").with(user("reader")))
                .andExpect(status().isBadRequest());
    }

    @Test void searchTreatsSqlAndWildcardsAsLiteralText() throws Exception {
        mvc.perform(get("/api/books").param("q","Alpha").with(user("reader")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].bookId").value("B0001"))
                .andExpect(jsonPath("$.items[0].stockQty").value(2))
                .andExpect(jsonPath("$.items[0].totalCount").value(7))
                .andExpect(jsonPath("$.items[0].stockCount").value(3))
                .andExpect(jsonPath("$.items[0].borrowedCount").value(4));
        mvc.perform(get("/api/books").param("q","science").with(user("reader")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].bookId").value("B0002"));
        mvc.perform(get("/api/books").param("q","b0002").with(user("reader")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/books").param("page","0").param("size","1").with(user("reader")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1));
        mvc.perform(get("/api/books").param("page","1").param("size","1").with(user("reader")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].bookId").value("B0002"));
        for (String query : new String[]{"%' OR 1=1 --", "%", "_"}) {
            mvc.perform(get("/api/books").param("q",query).with(user("reader")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        }
        mvc.perform(get("/api/books").param("page","-1").with(user("reader")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/books").param("size","51").with(user("reader")))
                .andExpect(status().isBadRequest());
    }

    @Test @Transactional
    void categoriesSeparatesOtherCategoryCountFromOtherRecordCount() throws Exception {
        jdbc.update("INSERT INTO library_stats (metric, biz_key, biz_value, stat_time) VALUES "
                + "('category', 'Economics', 12, '2026-12-17 11:00:00'),"
                + "('category', 'Literature', 40, '2026-12-17 11:00:00'),"
                + "('category', 'History', 30, '2026-12-17 11:00:00'),"
                + "('category', 'Science', 25, '2026-12-17 11:00:00'),"
                + "('category', 'Computer', 20, '2026-12-17 11:00:00'),"
                + "('category', 'SciFi', 18, '2026-12-17 11:00:00'),"
                + "('category', 'Psychology', 9, '2026-12-17 11:00:00')");

        mvc.perform(get("/api/statistics/categories").with(user("reader")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryCount").value(7))
                .andExpect(jsonPath("$.otherCategoryCount").value(2))
                .andExpect(jsonPath("$.otherCount").value(21))
                .andExpect(jsonPath("$.total").value(154))
                .andExpect(jsonPath("$.items.length()").value(5));
    }

    @Test @Transactional
    void emptyLibraryStatsReturnSafeEmptyResponses() throws Exception {
        jdbc.update("DELETE FROM library_stats");

        mvc.perform(get("/api/statistics/meta").with(user("reader")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(false))
                .andExpect(jsonPath("$.batchNumber").value(0))
                .andExpect(jsonPath("$.statTime").value(nullValue()));
        mvc.perform(get("/api/statistics/overview").with(user("reader")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(0))
                .andExpect(jsonPath("$.borrowed").value(0))
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.bookCount").value(0))
                .andExpect(jsonPath("$.borrowRate").value(0.0))
                .andExpect(jsonPath("$.previousBorrowRate").value(nullValue()))
                .andExpect(jsonPath("$.borrowRateDelta").value(nullValue()));
        mvc.perform(get("/api/statistics/ranking").with(user("reader")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.averageBorrowed").value(0.0));
        mvc.perform(get("/api/statistics/categories").with(user("reader")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.categoryCount").value(0))
                .andExpect(jsonPath("$.otherCategoryCount").value(0))
                .andExpect(jsonPath("$.otherCount").value(0));
        mvc.perform(get("/api/books").with(user("reader")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test void staticPagesAreServedWithoutInlineHandlers() throws Exception {
        for (String page : List.of("/login.html", "/register.html")) {
            String html = mvc.perform(get(page))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(html).doesNotContainPattern("(?i)<script(?![^>]*\\bsrc=)[^>]*>");
            assertThat(html).doesNotContainPattern("(?i)\\son[a-z]+\\s*=");
        }

        mvc.perform(get("/").with(user("reader")))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("index.html"));

        String index = mvc.perform(get("/index.html").with(user("reader")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(index).contains("id=\"overview-chart\"").contains("id=\"ranking-chart\"")
                .contains("id=\"category-chart\"");
        assertThat(index).doesNotContainPattern("(?i)<script(?![^>]*\\bsrc=)[^>]*>");
        assertThat(index).doesNotContainPattern("(?i)\\son[a-z]+\\s*=");

        mvc.perform(get("/css/app.css")).andExpect(status().isOk());
        mvc.perform(get("/js/app.js")).andExpect(status().isOk());
        mvc.perform(get("/webjars/echarts/5.6.0/dist/echarts.min.js")).andExpect(status().isOk());
        mvc.perform(get("/")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login.html"));
    }
}
