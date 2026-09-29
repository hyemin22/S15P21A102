package com.forever102.member.dto;

import com.forever102.member.domain.Domain;
import com.forever102.member.domain.MemberInterestKeyword;

public record InterestKeywordResponse(
        Long interestKeywordId,
        Long keywordId,
        String keyword,
        Domain domain
) {
    public static InterestKeywordResponse from(MemberInterestKeyword interestKeyword) {
        return from(interestKeyword, interestKeyword.getKeyword().getName());
    }

    /** {@code name} 은 화면에 보일 이름이다. 개념의 한국어 이름이 없으면 키워드 원문을 넘긴다. */
    public static InterestKeywordResponse from(MemberInterestKeyword interestKeyword, String name) {
        return new InterestKeywordResponse(
                interestKeyword.getId(),
                interestKeyword.getKeyword().getId(),
                name,
                interestKeyword.getKeyword().getDomain());
    }
}
