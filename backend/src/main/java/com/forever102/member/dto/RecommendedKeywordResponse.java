package com.forever102.member.dto;

import com.forever102.member.domain.Domain;
import com.forever102.trend.repository.KeywordRelationRepository.RecommendedKeywordProjection;
import java.math.BigDecimal;

public record RecommendedKeywordResponse(
        Long keywordId,
        String keyword,
        DomainResponse domain,
        BigDecimal relationScore
) {
    public static RecommendedKeywordResponse from(RecommendedKeywordProjection projection) {
        return from(projection, projection.getKeyword());
    }

    /** {@code name} 은 화면에 보일 이름이다. 개념의 한국어 이름이 없으면 키워드 원문을 넘긴다. */
    public static RecommendedKeywordResponse from(RecommendedKeywordProjection projection, String name) {
        return new RecommendedKeywordResponse(
                projection.getKeywordId(),
                name,
                DomainResponse.from(projection.getDomain()),
                projection.getRelationScore());
    }

    public record DomainResponse(Domain code, String name) {
        private static DomainResponse from(Domain domain) {
            return new DomainResponse(domain, domain.getName());
        }
    }
}
