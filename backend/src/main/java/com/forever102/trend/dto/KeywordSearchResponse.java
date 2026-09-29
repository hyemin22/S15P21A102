package com.forever102.trend.dto;

import com.forever102.member.domain.Domain;
import com.forever102.trend.domain.Keyword;
import com.forever102.trend.domain.KeywordMetric;
import com.forever102.trend.domain.Trend;
import com.forever102.trend.domain.TrendType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record KeywordSearchResponse(
        List<KeywordSearchItemResponse> content,
        int page,
        int size,
        boolean hasNext
) {
    /** {@code namesByKeywordId} 에 있는 키워드는 키워드 원문 대신 그 이름(개념의 한국어 이름)으로 내보낸다. */
    public static KeywordSearchResponse from(
            List<Keyword> keywords,
            Map<Long, String> namesByKeywordId,
            Map<Long, Trend> trendsByKeywordId,
            Map<Long, KeywordMetric> metricsByKeywordId,
            int page,
            int size,
            boolean hasNext
    ) {
        return new KeywordSearchResponse(keywords.stream()
                .map(keyword -> KeywordSearchItemResponse.from(keyword,
                        namesByKeywordId.getOrDefault(keyword.getId(), keyword.getName()),
                        trendsByKeywordId.get(keyword.getId()),
                        metricsByKeywordId.get(keyword.getId())))
                .toList(), page, size, hasNext);
    }

    public record KeywordSearchItemResponse(
            Long keywordId,
            String keyword,
            DomainResponse domain,
            Long trendId,
            List<TrendType> trendTypes,
            BigDecimal growthRate
    ) {
        private static KeywordSearchItemResponse from(
                Keyword keyword, String name, Trend trend, KeywordMetric metric) {
            // trendId 는 상세 진입 키라 trends 행이 있어야 하지만, 판정과 증감률은 지표 행에서
            // 오므로 그 행이 아직 없는 키워드도 검색 결과에는 값이 실린다.
            return new KeywordSearchItemResponse(keyword.getId(), name,
                    DomainResponse.from(keyword.getDomain()), trend == null ? null : trend.getId(),
                    metric == null ? List.of() : metric.getTrendTypes(),
                    metric == null ? null : metric.getGrowthRate());
        }
    }

    public record DomainResponse(Domain code, String name) {
        private static DomainResponse from(Domain domain) {
            return new DomainResponse(domain, domain.getName());
        }
    }
}
