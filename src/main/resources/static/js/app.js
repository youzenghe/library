(function () {
    'use strict';

    const client = window.LibraryClient;
    const POLL_INTERVAL_MS = 10000;
    const PAGE_SIZE = 8;
    const CATEGORY_COLORS = ['#255c55', '#c66b43', '#b3893c', '#587a86', '#748966', '#b6a894'];
    const RANKING_COLORS = ['#c66b43', '#255c55', '#4b7f77', '#71968f', '#96b2ac'];

    const byId = function (id) {
        return document.getElementById(id);
    };

    const elements = {
        metaStatTime: byId('meta-stat-time'),
        metaBatchNumber: byId('meta-batch-number'),
        refreshButton: byId('refresh-button'),
        accountName: byId('account-name'),
        logoutButton: byId('logout-button'),
        statusBanner: byId('status-banner'),
        emptyState: byId('empty-state'),
        emptyTitle: byId('empty-title'),
        emptyCopy: byId('empty-copy'),
        dashboardContent: byId('dashboard-content'),
        metricStock: byId('metric-stock'),
        metricBorrowed: byId('metric-borrowed'),
        metricBorrowRate: byId('metric-borrow-rate'),
        metricBorrowDelta: byId('metric-borrow-delta'),
        metricTotal: byId('metric-total'),
        metricBookCount: byId('metric-book-count'),
        overviewChart: byId('overview-chart'),
        overviewLegend: byId('overview-legend'),
        overviewFormula: byId('overview-formula'),
        hotBooksList: byId('hot-books-list'),
        hotBooksNote: byId('hot-books-note'),
        rankingChart: byId('ranking-chart'),
        rankingBasis: byId('ranking-basis'),
        categoryChart: byId('category-chart'),
        categoryDonutTotal: byId('category-donut-total'),
        categoryCount: byId('category-count'),
        categoryTotal: byId('category-total'),
        categoryAverage: byId('category-average'),
        categoryOther: byId('category-other'),
        categoryLegend: byId('category-legend'),
        categoryBasis: byId('category-basis'),
        donutCenter: document.querySelector('.donut-center'),
        searchForm: byId('search-form'),
        searchInput: byId('search-input'),
        searchClear: byId('search-clear'),
        searchSummary: byId('search-summary'),
        prevPage: byId('prev-page'),
        nextPage: byId('next-page'),
        pageInfo: byId('page-info'),
        bookTableBody: byId('book-table-body')
    };

    const state = {
        meta: null,
        loadedStatTime: null,
        hasLoaded: false,
        overview: null,
        ranking: null,
        categories: null,
        search: {
            query: '',
            page: 0,
            size: PAGE_SIZE,
            total: 0,
            items: []
        },
        charts: new Map()
    };

    let refreshInFlight = null;
    let searchSequence = 0;
    let resizeTimer = null;
    let bannerTimer = null;

    function createElement(tagName, className, text) {
        const element = document.createElement(tagName);
        if (className) {
            element.className = className;
        }
        if (text !== undefined && text !== null) {
            element.textContent = String(text);
        }
        return element;
    }

    function setText(element, value) {
        element.textContent = value;
    }

    function showBanner(message, tone, autoClearMs) {
        window.clearTimeout(bannerTimer);
        client.showMessage(elements.statusBanner, message, tone);
        if (message && autoClearMs) {
            bannerTimer = window.setTimeout(function () {
                client.showMessage(elements.statusBanner, '', 'neutral');
            }, autoClearMs);
        }
    }

    function showEmpty(title, copy) {
        elements.emptyTitle.textContent = title;
        elements.emptyCopy.textContent = copy;
        elements.emptyState.hidden = false;
        elements.dashboardContent.hidden = true;
    }

    function showDashboard() {
        elements.emptyState.hidden = true;
        elements.dashboardContent.hidden = false;
    }

    function renderMeta(meta) {
        if (meta && meta.ready && meta.statTime) {
            elements.metaStatTime.textContent = meta.statTime;
            elements.metaBatchNumber.textContent = '第 ' + client.formatInteger(meta.batchNumber) + ' 批';
            return;
        }
        elements.metaStatTime.textContent = '暂无数据';
        elements.metaBatchNumber.textContent = '0 批';
    }

    function handleActionError(error, prefix) {
        if (error && error.status === 401) {
            client.redirectToLogin();
            return;
        }
        const message = (prefix || '') + (error && error.message ? error.message : '请求失败');
        showBanner(message, 'error');
    }

    function fetchBooks(query, page) {
        const queryString = '?q=' + encodeURIComponent(query)
            + '&page=' + encodeURIComponent(page)
            + '&size=' + encodeURIComponent(state.search.size);
        return client.request('/api/books' + queryString, {cache: 'no-store'});
    }

    async function fetchBooksWithFallback(query, page) {
        const books = await fetchBooks(query, page);
        if (books.total > 0 && books.items.length === 0 && books.page > 0) {
            return fetchBooks(query, 0);
        }
        return books;
    }

    async function loadDashboard(meta) {
        const query = state.search.query;
        const page = state.search.page;
        const results = await Promise.all([
            client.request('/api/statistics/overview', {cache: 'no-store'}),
            client.request('/api/statistics/ranking?limit=5', {cache: 'no-store'}),
            client.request('/api/statistics/categories', {cache: 'no-store'}),
            fetchBooksWithFallback(query, page)
        ]);

        state.overview = results[0];
        state.ranking = results[1];
        state.categories = results[2];
        state.search.query = query;
        state.search.page = results[3].page;
        state.search.size = results[3].size;
        state.search.total = results[3].total;
        state.search.items = results[3].items;

        showDashboard();
        renderOverview(state.overview);
        renderHotBooks(state.ranking);
        renderRanking(state.ranking);
        renderCategories(state.categories);
        renderSearch();
        window.requestAnimationFrame(resizeCharts);
        state.loadedStatTime = meta.statTime;
        state.hasLoaded = true;
    }

    async function refreshMeta(force, manual) {
        if (refreshInFlight) {
            return refreshInFlight;
        }

        if (manual && elements.refreshButton) {
            elements.refreshButton.disabled = true;
            elements.refreshButton.textContent = '刷新中...';
        }

        refreshInFlight = (async function () {
            try {
                const previousStatTime = state.loadedStatTime;
                const meta = await client.request('/api/statistics/meta', {cache: 'no-store'});
                state.meta = meta;
                renderMeta(meta);

                if (!meta.ready) {
                    state.loadedStatTime = null;
                    state.hasLoaded = false;
                    showBanner('', 'neutral');
                    showEmpty(
                        '暂无统计批次',
                        '当前 library_stats 中没有可展示的汇总结果。请先完成 Producer、Flume、Hive 分析和 Sqoop 导出。'
                    );
                    return;
                }

                const statChanged = Boolean(previousStatTime && previousStatTime !== meta.statTime);
                const changed = force || !previousStatTime || statChanged;
                if (changed) {
                    if (!state.hasLoaded) {
                        showBanner('正在读取最新统计快照...', 'info');
                    }
                    await loadDashboard(meta);
                }
                if (statChanged) {
                    showBanner(
                        '已更新至第 ' + client.formatInteger(meta.batchNumber) + ' 批快照（' + meta.statTime + '）',
                        'success',
                        6000
                    );
                } else if (manual) {
                    showBanner(
                        '已是最新快照（第 ' + client.formatInteger(meta.batchNumber) + ' 批 · ' + meta.statTime + '）',
                        'info',
                        4000
                    );
                } else {
                    showBanner('', 'neutral');
                }
            } catch (error) {
                if (error && error.status === 401) {
                    client.redirectToLogin();
                    return;
                }
                const message = error && error.message ? error.message : '请求失败';
                showBanner(error && error.status === 503 ? message : ('刷新统计数据失败：' + message), 'error');
                if (!state.hasLoaded) {
                    showEmpty('暂时无法读取统计结果', message);
                }
            } finally {
                if (manual && elements.refreshButton) {
                    elements.refreshButton.disabled = false;
                    elements.refreshButton.textContent = '立即刷新';
                }
                refreshInFlight = null;
            }
        })();

        return refreshInFlight;
    }

    function renderOverview(overview) {
        setText(elements.metricStock, client.formatInteger(overview.stock));
        setText(elements.metricBorrowed, client.formatInteger(overview.borrowed));
        setText(elements.metricBorrowRate, client.formatPercent(overview.borrowRate, 1));
        setText(elements.metricTotal, client.formatInteger(overview.total));
        setText(elements.metricBookCount, client.formatInteger(overview.bookCount));
        setText(elements.overviewFormula, overview.borrowRateFormula || '出借率 = 出借记录数 ÷ 总记录数 × 100%');

        const deltaLabel = elements.metricBorrowDelta;
        if (overview.previousBorrowRate === null || overview.previousBorrowRate === undefined) {
            deltaLabel.textContent = '暂无上一批对比基准';
            deltaLabel.dataset.tone = 'neutral';
        } else {
            const delta = Number(overview.borrowRateDelta) || 0;
            const direction = delta > 0 ? '上升' : delta < 0 ? '下降' : '持平';
            deltaLabel.textContent = '较上一批 ' + client.formatPercent(overview.previousBorrowRate, 1)
                + ' · ' + direction + ' ' + client.formatDecimal(Math.abs(delta), 1) + ' 个百分点';
            deltaLabel.dataset.tone = delta > 0 ? 'up' : delta < 0 ? 'down' : 'flat';
        }

        const total = Number(overview.total) || 0;
        const items = [
            {name: '在库', value: Number(overview.stock) || 0, color: '#255c55'},
            {name: '出借', value: Number(overview.borrowed) || 0, color: '#c66b43'}
        ];
        renderOverviewLegend(items, total);
        renderOverviewChart(items, total);
    }

    function renderOverviewLegend(items, total) {
        const fragment = document.createDocumentFragment();
        items.forEach(function (item) {
            const row = createElement('div', 'legend-row');
            const dot = createElement('span', 'legend-row__dot');
            dot.style.backgroundColor = item.color;
            const name = createElement('span', 'legend-row__name', item.name);
            const value = createElement(
                'span',
                'legend-row__value',
                client.formatInteger(item.value) + ' · ' + (total > 0 ? client.formatPercent(item.value / total * 100, 1) : '—')
            );
            row.appendChild(dot);
            row.appendChild(name);
            row.appendChild(value);
            fragment.appendChild(row);
        });
        elements.overviewLegend.replaceChildren(fragment);
    }

    function renderOverviewChart(items, total) {
        if (total <= 0 || !window.echarts) {
            markChartEmpty(elements.overviewChart, 'overview', window.echarts ? '暂无在库或出借记录' : '图表组件加载失败');
            return;
        }

        const chart = getChart('overview', elements.overviewChart);
        clearChartEmpty(elements.overviewChart);
        const chartData = items.filter(function (item) {
            return item.value > 0;
        }).map(function (item) {
            return {
                name: item.name,
                value: item.value,
                itemStyle: {color: item.color}
            };
        });

        chart.setOption({
            animation: !prefersReducedMotion(),
            animationDuration: 520,
            tooltip: {
                trigger: 'item',
                renderMode: 'richText',
                formatter: function (params) {
                    return params.name + '：' + client.formatInteger(params.value)
                        + ' 条（' + client.formatPercent(params.percent, 1) + '）';
                }
            },
            series: [{
                type: 'pie',
                radius: '66%',
                center: ['50%', '52%'],
                startAngle: 90,
                minAngle: 2,
                avoidLabelOverlap: true,
                selectedMode: false,
                itemStyle: {
                    borderColor: '#f5efe3',
                    borderWidth: 3
                },
                label: {
                    show: true,
                    color: '#263a34',
                    fontSize: 12,
                    fontWeight: 700,
                    lineHeight: 17,
                    formatter: function (params) {
                        return params.name + '\n' + client.formatPercent(params.percent, 1);
                    }
                },
                labelLine: {
                    length: 10,
                    length2: 8,
                    lineStyle: {color: '#c9c0b1'}
                },
                data: chartData
            }]
        }, true);
    }

    function renderHotBooks(ranking) {
        const items = (ranking.items || []).slice(0, 3);
        elements.hotBooksList.replaceChildren();
        if (items.length === 0) {
            const empty = createElement('li', 'hot-book--empty', '当前批次暂无可展示的出借记录。');
            elements.hotBooksList.appendChild(empty);
        } else {
            items.forEach(function (book, index) {
                const item = createElement('li', 'hot-book');
                const rank = createElement('span', 'hot-book__rank', '0' + (index + 1));
                const body = createElement('div', 'hot-book__body');
                body.appendChild(createElement('strong', null, book.bookName));
                body.appendChild(createElement('span', null, book.bookId + ' · ' + book.category));
                const count = createElement('span', 'hot-book__count');
                count.appendChild(document.createTextNode(client.formatInteger(book.borrowedCount)));
                count.appendChild(createElement('small', null, '次出借'));
                item.appendChild(rank);
                item.appendChild(body);
                item.appendChild(count);
                elements.hotBooksList.appendChild(item);
            });
        }

        const bookCount = state.overview ? client.formatInteger(state.overview.bookCount) : '—';
        elements.hotBooksNote.textContent = '按出借记录数排序，仅统计出借次数大于 0 的图书；当前共 '
            + bookCount + ' 种图书参与统计。';
    }

    function renderRanking(ranking) {
        const items = (ranking.items || []).slice(0, 5);
        const average = Number(ranking.averageBorrowed) || 0;
        elements.rankingBasis.textContent = '对比基准：全部图书每本平均出借 '
            + client.formatDecimal(average, 2) + ' 次。';

        if (items.length === 0 || !window.echarts) {
            markChartEmpty(
                elements.rankingChart,
                'ranking',
                window.echarts ? '当前批次暂无借阅排行' : '图表组件加载失败'
            );
            return;
        }

        const chart = getChart('ranking', elements.rankingChart);
        clearChartEmpty(elements.rankingChart);
        const ordered = items.map(function (book, index) {
            return {
                book: book,
                color: RANKING_COLORS[index] || '#255c55'
            };
        }).reverse();

        const series = {
            type: 'bar',
            barMaxWidth: 24,
            data: ordered.map(function (entry) {
                return {
                    value: entry.book.borrowedCount,
                    itemStyle: {
                        color: entry.color,
                        borderRadius: [0, 6, 6, 0]
                    }
                };
            }),
            label: {
                show: true,
                position: 'right',
                color: '#2b4039',
                fontSize: 12,
                fontWeight: 700,
                formatter: function (params) {
                    return client.formatInteger(params.value) + ' 次';
                }
            }
        };

        if (average > 0) {
            series.markLine = {
                silent: true,
                symbol: 'none',
                lineStyle: {
                    color: '#b3893c',
                    type: 'dashed',
                    width: 1.5
                },
                label: {
                    position: 'insideEndTop',
                    color: '#80601d',
                    fontSize: 11,
                    formatter: '平均 ' + client.formatDecimal(average, 2) + ' 次'
                },
                data: [{xAxis: average}]
            };
        }

        chart.setOption({
            animation: !prefersReducedMotion(),
            animationDuration: 520,
            grid: {left: 8, right: 58, top: 16, bottom: 8, containLabel: true},
            tooltip: {
                trigger: 'axis',
                axisPointer: {type: 'shadow'},
                renderMode: 'richText',
                formatter: function (params) {
                    const first = Array.isArray(params) ? params[0] : params;
                    if (!first) {
                        return '';
                    }
                    return first.name + '\n出借 ' + client.formatInteger(first.value) + ' 次';
                }
            },
            xAxis: {
                type: 'value',
                minInterval: 1,
                axisLine: {show: false},
                axisTick: {show: false},
                axisLabel: {color: '#7a847e', fontSize: 11},
                splitLine: {
                    lineStyle: {color: '#e5ddcf', type: 'dashed'}
                }
            },
            yAxis: {
                type: 'category',
                data: ordered.map(function (entry) {
                    return entry.book.bookName;
                }),
                axisLine: {show: false},
                axisTick: {show: false},
                axisLabel: {
                    color: '#334842',
                    fontSize: 12,
                    width: 112,
                    overflow: 'truncate'
                }
            },
            series: [series]
        }, true);
    }

    function renderCategories(categories) {
        const baseItems = (categories.items || []).map(function (item) {
            return {name: item.name, value: Number(item.count) || 0};
        });
        const topSum = baseItems.reduce(function (sum, item) {
            return sum + item.value;
        }, 0);
        const total = Number(categories.total) || 0;
        const otherRecords = Math.max(0, total - topSum);
        const slices = baseItems.slice();
        if (otherRecords > 0) {
            slices.push({name: '其他', value: otherRecords});
        }

        setText(elements.categoryCount, client.formatInteger(categories.categoryCount));
        setText(elements.categoryTotal, client.formatInteger(total));
        setText(elements.categoryDonutTotal, client.formatInteger(total));
        elements.donutCenter.hidden = total <= 0;
        if (categories.categoryCount > 0) {
            setText(elements.categoryAverage, client.formatDecimal(total / categories.categoryCount, 2) + ' 条');
        } else {
            setText(elements.categoryAverage, '—');
        }
        const otherCategoryCount = categories.otherCategoryCount !== undefined && categories.otherCategoryCount !== null
            ? Number(categories.otherCategoryCount) || 0
            : Math.max(0, (Number(categories.categoryCount) || 0) - baseItems.length);
        if (otherCategoryCount > 0 && otherRecords > 0) {
            setText(elements.categoryOther, client.formatInteger(otherCategoryCount) + ' 类 / '
                + client.formatInteger(otherRecords) + ' 条');
        } else {
            setText(elements.categoryOther, '无');
        }
        elements.categoryBasis.textContent = '占比以 ' + client.formatInteger(total)
            + ' 条类别记录为分母；前 5 类之外合并为“其他”。';

        renderCategoryLegend(slices, total);
        renderCategoryChart(slices, total);
    }

    function renderCategoryLegend(slices, total) {
        if (slices.length === 0) {
            elements.categoryLegend.replaceChildren(createElement('p', 'panel-note', '当前批次暂无类别数据。'));
            return;
        }

        const fragment = document.createDocumentFragment();
        slices.forEach(function (slice, index) {
            const item = createElement('div', 'category-legend-item');
            const dot = createElement('span', 'legend-row__dot');
            dot.style.backgroundColor = CATEGORY_COLORS[index % CATEGORY_COLORS.length];
            const name = createElement('span', 'legend-row__name', slice.name);
            const value = createElement('span', 'legend-row__value');
            value.appendChild(document.createTextNode(client.formatInteger(slice.value)));
            value.appendChild(createElement(
                'small',
                null,
                total > 0 ? client.formatPercent(slice.value / total * 100, 1) : '—'
            ));
            item.appendChild(dot);
            item.appendChild(name);
            item.appendChild(value);
            fragment.appendChild(item);
        });
        elements.categoryLegend.replaceChildren(fragment);
    }

    function renderCategoryChart(slices, total) {
        if (slices.length === 0 || total <= 0 || !window.echarts) {
            markChartEmpty(
                elements.categoryChart,
                'category',
                window.echarts ? '暂无类别统计' : '图表组件加载失败'
            );
            return;
        }

        const chart = getChart('category', elements.categoryChart);
        clearChartEmpty(elements.categoryChart);
        chart.setOption({
            animation: !prefersReducedMotion(),
            animationDuration: 520,
            tooltip: {
                trigger: 'item',
                renderMode: 'richText',
                formatter: function (params) {
                    return params.name + '：' + client.formatInteger(params.value) + ' 条（'
                        + client.formatPercent(params.percent, 1) + ' / 全部 ' + client.formatInteger(total) + ' 条）';
                }
            },
            series: [{
                type: 'pie',
                radius: ['54%', '76%'],
                center: ['50%', '50%'],
                startAngle: 90,
                minAngle: 2,
                padAngle: 2,
                avoidLabelOverlap: true,
                selectedMode: false,
                itemStyle: {
                    borderColor: '#fffdf8',
                    borderWidth: 2,
                    borderRadius: 5
                },
                label: {show: false},
                labelLine: {show: false},
                data: slices.map(function (slice, index) {
                    return {
                        name: slice.name,
                        value: slice.value,
                        itemStyle: {
                            color: CATEGORY_COLORS[index % CATEGORY_COLORS.length]
                        }
                    };
                })
            }]
        }, true);
    }

    function renderSearch() {
        const query = state.search.query;
        const total = Number(state.search.total) || 0;
        const page = Number(state.search.page) || 0;
        const size = Number(state.search.size) || PAGE_SIZE;
        const totalPages = Math.max(1, Math.ceil(total / size));
        const items = state.search.items || [];

        elements.searchSummary.textContent = query
            ? '关键词“' + query + '”命中 ' + client.formatInteger(total) + ' 本图书'
            : '当前批次共 ' + client.formatInteger(total) + ' 本图书';
        elements.pageInfo.textContent = '第 ' + (page + 1) + ' / ' + totalPages + ' 页';
        elements.prevPage.disabled = page <= 0;
        elements.nextPage.disabled = page + 1 >= totalPages;

        elements.bookTableBody.replaceChildren();
        if (items.length === 0) {
            const row = document.createElement('tr');
            const cell = createElement(
                'td',
                'table-empty',
                query ? '未找到与“' + query + '”匹配的图书。' : '当前批次暂无图书信息。'
            );
            cell.colSpan = 7;
            row.appendChild(cell);
            elements.bookTableBody.appendChild(row);
            return;
        }

        const fragment = document.createDocumentFragment();
        items.forEach(function (book) {
            const row = document.createElement('tr');
            row.appendChild(createElement('td', 'book-id', book.bookId));
            row.appendChild(createElement('td', 'book-name', book.bookName));
            row.appendChild(createElement('td', null, book.category));

            const stockQty = createElement('td', 'num', client.formatInteger(book.stockQty));
            const stockCount = createElement('td', 'num', client.formatInteger(book.stockCount));
            const borrowedCount = createElement('td', 'num', client.formatInteger(book.borrowedCount));
            row.appendChild(stockQty);
            row.appendChild(stockCount);
            row.appendChild(borrowedCount);

            const statusCell = document.createElement('td');
            statusCell.appendChild(createStatusBadge(book));
            row.appendChild(statusCell);
            fragment.appendChild(row);
        });
        elements.bookTableBody.appendChild(fragment);
    }

    function createStatusBadge(book) {
        const stockCount = Number(book.stockCount) || 0;
        const borrowedCount = Number(book.borrowedCount) || 0;
        let label = '暂无状态';
        let tone = 'neutral';

        if (stockCount > 0 && borrowedCount > 0) {
            label = '在库 / 出借';
            tone = 'mixed';
        } else if (borrowedCount > 0) {
            label = '出借';
            tone = 'borrowed';
        } else if (stockCount > 0) {
            label = '在库';
            tone = 'stock';
        }

        const badge = createElement('span', 'status-badge status-badge--' + tone, label);
        badge.title = '在库记录 ' + client.formatInteger(stockCount) + '，出借记录 ' + client.formatInteger(borrowedCount);
        return badge;
    }

    async function refreshSearch(prefix) {
        const requestSequence = ++searchSequence;
        const query = state.search.query;
        const page = state.search.page;
        try {
            const books = await fetchBooksWithFallback(query, page);
            if (requestSequence !== searchSequence) {
                return;
            }
            state.search.query = query;
            state.search.page = books.page;
            state.search.size = books.size;
            state.search.total = books.total;
            state.search.items = books.items;
            renderSearch();
            showBanner('', 'neutral');
        } catch (error) {
            if (requestSequence !== searchSequence) {
                return;
            }
            handleActionError(error, prefix);
        }
    }

    function getChart(key, element) {
        let chart = state.charts.get(key);
        if (!chart || chart.isDisposed()) {
            chart = window.echarts.init(element, null, {renderer: 'canvas'});
            state.charts.set(key, chart);
        }
        return chart;
    }

    function markChartEmpty(element, chartKey, message) {
        const chart = state.charts.get(chartKey);
        if (chart && !chart.isDisposed()) {
            chart.clear();
        }
        element.dataset.empty = 'true';
        element.dataset.emptyText = message;
    }

    function clearChartEmpty(element) {
        delete element.dataset.empty;
        delete element.dataset.emptyText;
    }

    function resizeCharts() {
        state.charts.forEach(function (chart) {
            if (chart && !chart.isDisposed()) {
                chart.resize();
            }
        });
    }

    function prefersReducedMotion() {
        return window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    }

    function bindEvents() {
        elements.searchForm.addEventListener('submit', async function (event) {
            event.preventDefault();
            const query = elements.searchInput.value.trim();
            if (query.length > 128) {
                showBanner('搜索关键词不能超过 128 个字符。', 'error');
                return;
            }
            state.search.query = query;
            state.search.page = 0;
            await refreshSearch('搜索失败：');
        });

        elements.searchClear.addEventListener('click', async function () {
            elements.searchInput.value = '';
            state.search.query = '';
            state.search.page = 0;
            await refreshSearch('清空搜索失败：');
        });

        elements.prevPage.addEventListener('click', async function () {
            if (state.search.page <= 0) {
                return;
            }
            state.search.page -= 1;
            await refreshSearch('翻页失败：');
        });

        elements.nextPage.addEventListener('click', async function () {
            const totalPages = Math.max(1, Math.ceil(state.search.total / state.search.size));
            if (state.search.page + 1 >= totalPages) {
                return;
            }
            state.search.page += 1;
            await refreshSearch('翻页失败：');
        });

        if (elements.refreshButton) {
            elements.refreshButton.addEventListener('click', function () {
                refreshMeta(true, true);
            });
        }

        elements.logoutButton.addEventListener('click', async function () {
            const originalText = elements.logoutButton.textContent;
            elements.logoutButton.disabled = true;
            elements.logoutButton.textContent = '正在退出...';
            try {
                const headers = await client.csrfHeader();
                await client.request('/api/auth/logout', {method: 'POST', headers: headers});
                window.location.assign('/login.html');
            } catch (error) {
                if (error && error.status === 401) {
                    client.redirectToLogin();
                    return;
                }
                handleActionError(error, '退出登录失败：');
                elements.logoutButton.disabled = false;
                elements.logoutButton.textContent = originalText;
            }
        });

        window.addEventListener('resize', function () {
            window.clearTimeout(resizeTimer);
            resizeTimer = window.setTimeout(resizeCharts, 120);
        });

        document.addEventListener('visibilitychange', function () {
            if (!document.hidden) {
                refreshMeta(false);
            }
        });
    }

    async function init() {
        bindEvents();
        try {
            const me = await client.request('/api/auth/me', {cache: 'no-store'});
            elements.accountName.textContent = me.username || '已登录';
        } catch (error) {
            if (error && error.status === 401) {
                client.redirectToLogin();
                return;
            }
            elements.accountName.textContent = '未知用户';
        }

        await refreshMeta(true);
        window.setInterval(function () {
            refreshMeta(false);
        }, POLL_INTERVAL_MS);
    }

    init();
})();
