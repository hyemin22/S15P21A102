package com.forever102.trend.dto;

import com.forever102.trend.domain.KeywordRelation;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record TrendRelatedKeywordResponse(
        Long trendId,
        List<RelatedKeywordResponse> relatedKeywords
) {
    public static TrendRelatedKeywordResponse from(
            Long trendId, List<KeywordRelation> relations) {
        return from(trendId, relations, Map.of());
    }

    /** {@code namesByKeywordId} 에 있는 연관 키워드는 원문 대신 그 이름(개념의 한국어 이름)으로 내보낸다. */
    public static TrendRelatedKeywordResponse from(
            Long trendId, List<KeywordRelation> relations, Map<Long, String> namesByKeywordId) {
        return new TrendRelatedKeywordResponse(trendId, relations.stream()
                .map(relation -> RelatedKeywordResponse.from(relation, namesByKeywordId.getOrDefault(
                        relation.getTargetKeyword().getId(), relation.getTargetKeyword().getName())))
                .toList());
    }

    public record RelatedKeywordResponse(
            Long keywordId,
            String keyword,
            BigDecimal relationScore
    ) {
        private static RelatedKeywordResponse from(KeywordRelation relation, String name) {
            return new RelatedKeywordResponse(relation.getTargetKeyword().getId(),
                    name, relation.getRelationScore());
        }
    }
}
