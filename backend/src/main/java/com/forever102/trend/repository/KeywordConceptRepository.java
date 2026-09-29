package com.forever102.trend.repository;

import com.forever102.member.domain.Domain;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;

/**
 * 키워드가 붙은 개념의 대표 이름을 읽습니다. 대표 이름은 개념 사전의 영어 표기입니다.
 *
 * 개념 표(pl_concept · pl_concept_expression)는 파이프라인이 만들고 채웁니다. 서비스 마이그레이션에
 * 없는 표라 엔티티로 두지 않고 읽기만 합니다. 키워드를 개념에 잇는 규칙은 파이프라인이 순위를 접을 때
 * 쓰는 것과 같습니다. 정규화 이름이 표현과 같으면 그 개념에 붙고, 한 표기가 두 개념에 걸리면
 * (디자이너이자 브랜드인 이름) 어느 쪽 이름도 붙이지 않습니다.
 *
 * 원문이 영어 표현이면 이름을 붙이지 않습니다. 원문 옆에 적을 이름이라, 영어 원문에 붙이면
 * accessories (accessory) · SS27 (season) 처럼 같은 말을 대표 이름으로 한 번 더 적게 됩니다.
 * 이탈리아어·프랑스어도 알파벳을 써서 글자 모양으로는 가를 수 없으므로 표현의 언어(lang)를 봅니다.
 * 여러 언어의 표현에 걸린 키워드는 그중 하나라도 영어면 영어 원문으로 봅니다.
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class KeywordConceptRepository {

    /** 표 이름을 소문자로 견줍니다. H2 는 따옴표 없는 이름을 대문자로 적어 둡니다. */
    private static final String TABLES_SQL = """
            select count(distinct lower(table_name))
            from information_schema.tables
            where lower(table_name) in ('pl_concept', 'pl_concept_expression')
            """;

    private static final String NAMES_SQL = """
            select keyword.id, min(concept.canonical_name)
            from keywords keyword
            join pl_concept_expression concept_expression
              on concept_expression.normalized = keyword.normalized_name
             and concept_expression.status = 'ACTIVE'
            join pl_concept concept
              on concept.id = concept_expression.concept_id
             and concept.status = 'ACTIVE'
            where keyword.id in (:keywordIds)
            group by keyword.id
            having count(distinct concept.id) = 1
               and sum(case when concept_expression.lang = 'en' then 1 else 0 end) = 0
            """;

    /**
     * 이름 조회와 같은 잇기 규칙으로, 한국어 이름이 있는 개념에 붙은 키워드만 담습니다. 개념 사전은 패션
     * 어휘뿐이라 다른 분야 키워드에는 잇지 않습니다. 철자만 같은 패션 개념이 붙기 때문입니다.
     */
    private static final String KOREAN_NAMES_SQL = """
            select keyword.id, max(concept.display_ko)
            from keywords keyword
            join pl_concept_expression concept_expression
              on concept_expression.normalized = keyword.normalized_name
             and concept_expression.status = 'ACTIVE'
            join pl_concept concept
              on concept.id = concept_expression.concept_id
             and concept.status = 'ACTIVE'
            where keyword.id in (:keywordIds)
              and keyword.domain = 'FASHION'
            group by keyword.id
            having count(distinct concept.id) = 1
               and max(concept.display_ko) <> ''
            """;

    /*
     * 검색어가 개념의 어느 표기에든 들어 있으면 그 개념을 찾고, 개념마다 키워드 하나만 돌려줍니다.
     * 그래서 트렌치코트 · trench coat · トレンチコート 가 같은 결과가 됩니다. 개념에 속한 키워드 중에서는
     * 트렌드가 있고 최근 24시간 언급이 가장 많은 것을 고릅니다. 순위가 개념을 접을 때 대표로 내세우는
     * 키워드와 같은 것이 되도록 고른 기준입니다.
     *
     * 개념에 잇는 것은 패션 키워드뿐입니다(한국어 이름 조회와 같은 이유). 개념이 없는 키워드는
     * 지금처럼 이름으로 찾되, 개념 결과와 트렌드가 있는 것 뒤로 보냅니다. 조사가 붙은 채 뽑힌
     * 표기(트렌치코트와)가 이쪽이라 앞에 나오지 않게 하려는 것입니다.
     */
    private static final String SEARCH_SQL = """
            with matched_concept as (
                select concept.id as concept_id,
                       case when lower(concept.canonical_name) = :query
                                 or concept.display_ko = :query
                                 or exists (select 1 from pl_concept_expression expression
                                            where expression.concept_id = concept.id
                                              and expression.status = 'ACTIVE'
                                              and expression.normalized = :query)
                            then 0 else 1 end as exactness
                from pl_concept concept
                where concept.status = 'ACTIVE'
                  and (lower(concept.canonical_name) like :pattern escape '!'
                       or concept.display_ko like :pattern escape '!'
                       or exists (select 1 from pl_concept_expression expression
                                  where expression.concept_id = concept.id
                                    and expression.status = 'ACTIVE'
                                    and expression.normalized like :pattern escape '!'))
            ),
            keyword_concept as (
                select keyword.id as keyword_id, min(expression.concept_id) as concept_id
                from keywords keyword
                join pl_concept_expression expression
                  on expression.normalized = keyword.normalized_name
                 and expression.status = 'ACTIVE'
                join pl_concept concept
                  on concept.id = expression.concept_id
                 and concept.status = 'ACTIVE'
                where keyword.domain = 'FASHION'
                group by keyword.id
                having count(distinct expression.concept_id) = 1
            ),
            candidate as (
                select keyword.id as keyword_id,
                       keyword_concept.concept_id,
                       case when keyword.normalized_name = :query then 0
                            else coalesce(matched_concept.exactness, 1) end as exactness,
                       case when trend.id is null then 0 else 1 end as has_trend,
                       coalesce(metric.mention_count, 0) as mentions
                from keywords keyword
                left join keyword_concept on keyword_concept.keyword_id = keyword.id
                left join matched_concept on matched_concept.concept_id = keyword_concept.concept_id
                left join trends trend on trend.keyword_id = keyword.id
                left join keyword_metrics metric
                  on metric.keyword_id = keyword.id
                 and metric.period = '24H'
                 and metric.period_start = :recentStart
                 and metric.period_end = :recentEnd
                where (cast(:domain as varchar(20)) is null
                       or keyword.domain = cast(:domain as varchar(20)))
                  and (matched_concept.concept_id is not null
                       or keyword.normalized_name like :pattern escape '!')
            ),
            ranked as (
                select candidate.*,
                       row_number() over (
                           partition by coalesce(candidate.concept_id, -candidate.keyword_id)
                           order by candidate.has_trend desc, candidate.mentions desc, candidate.keyword_id
                       ) as place
                from candidate
            )
            select ranked.keyword_id, concept.display_ko
            from ranked
            left join pl_concept concept on concept.id = ranked.concept_id
            where ranked.place = 1
            order by ranked.exactness,
                     case when ranked.concept_id is null then 1 else 0 end + (1 - ranked.has_trend),
                     ranked.mentions desc,
                     ranked.keyword_id
            limit :limit offset :offset
            """;

    private final EntityManager entityManager;

    /**
     * keywordId → 개념의 한국어 이름. 화면에 키워드 원문 대신 보여 줄 이름입니다. 키워드가 어느 언어로
     * 뽑혔든(pelle · cuir · leather) 같은 이름(가죽)이 나옵니다. 한국어 이름이 없거나, 개념이 없거나,
     * 두 개념에 걸린 키워드는 담지 않으므로 호출하는 쪽이 원문을 그대로 씁니다.
     */
    public Map<Long, String> findKoreanNames(Collection<Long> keywordIds) {
        if (keywordIds.isEmpty() || !tablesPresent()) {
            return Map.of();
        }
        List<?> rows = entityManager.createNativeQuery(KOREAN_NAMES_SQL)
                .setParameter("keywordIds", keywordIds)
                .getResultList();
        Map<Long, String> names = new HashMap<>();
        for (Object row : rows) {
            Object[] columns = (Object[]) row;
            names.put(((Number) columns[0]).longValue(), (String) columns[1]);
        }
        return Map.copyOf(names);
    }

    /** 검색 결과 한 줄. 개념에 한국어 이름이 있으면 {@code name} 에 실립니다. */
    public record SearchHit(Long keywordId, String name) {
    }

    /**
     * 개념 단위로 키워드를 찾습니다. 개념 표가 없는 곳에서는 비어 있는 값을 돌려주고, 호출하는 쪽이
     * 이름 검색으로 되돌아갑니다. {@code limit} 보다 하나 더 달라고 하면 다음 쪽이 있는지 알 수 있습니다.
     */
    public Optional<List<SearchHit>> search(
            String query, Domain domain, OffsetDateTime recentStart, OffsetDateTime recentEnd,
            int offset, int limit) {
        if (!tablesPresent()) {
            return Optional.empty();
        }
        String pattern = "%" + query.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        List<?> rows = entityManager.createNativeQuery(SEARCH_SQL)
                .setParameter("query", query)
                .setParameter("pattern", pattern)
                .setParameter("domain", domain == null ? null : domain.name())
                .setParameter("recentStart", recentStart)
                .setParameter("recentEnd", recentEnd)
                .setParameter("limit", limit)
                .setParameter("offset", offset)
                .getResultList();
        return Optional.of(rows.stream()
                .map(row -> (Object[]) row)
                .map(columns -> new SearchHit(((Number) columns[0]).longValue(), (String) columns[1]))
                .toList());
    }

    /** 한 번 보이면 다시 묻지 않습니다. 파이프라인이 만든 표가 도로 사라지지는 않습니다. */
    private volatile boolean tablesPresent;
    private volatile boolean absenceLogged;

    /** keywordId → 개념 대표 이름. 개념이 없거나, 두 개념에 걸리거나, 영어 원문인 키워드는 담지 않습니다. */
    public Map<Long, String> findConceptNames(Collection<Long> keywordIds) {
        if (keywordIds.isEmpty() || !tablesPresent()) {
            return Map.of();
        }
        List<?> rows = entityManager.createNativeQuery(NAMES_SQL)
                .setParameter("keywordIds", keywordIds)
                .getResultList();
        Map<Long, String> names = new HashMap<>();
        for (Object row : rows) {
            Object[] columns = (Object[]) row;
            names.put(((Number) columns[0]).longValue(), (String) columns[1]);
        }
        return Map.copyOf(names);
    }

    /*
     * 표가 없는 곳(로컬 H2)에서 조회를 그대로 던지면 그 나라 화면이 통째로 실패합니다. 영어 이름은
     * 덧붙이는 것이라, 없으면 원문만 내보냅니다. PostgreSQL 은 실패한 문장 하나로 트랜잭션 전체가
     * 멈추므로, 던지고 잡는 대신 먼저 묻습니다.
     */
    private boolean tablesPresent() {
        if (tablesPresent) {
            return true;
        }
        Number count = (Number) entityManager.createNativeQuery(TABLES_SQL).getSingleResult();
        tablesPresent = count.intValue() == 2;
        if (!tablesPresent && !absenceLogged) {
            absenceLogged = true;
            log.warn("개념 표(pl_concept · pl_concept_expression)가 없어 키워드에 영어 이름을 붙이지 않는다.");
        }
        return tablesPresent;
    }
}
