package com.forever102.trend.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.forever102.member.domain.Domain;
import com.forever102.trend.domain.Keyword;
import com.forever102.trend.domain.Trend;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import(KeywordConceptRepository.class)
class KeywordConceptRepositoryTest {

    @Autowired EntityManager entityManager;
    @Autowired KeywordConceptRepository keywordConceptRepository;

    @Test
    @DisplayName("정규화 이름이 표현과 같은 키워드에 그 개념의 대표 이름을 붙인다")
    void findsConceptNameByNormalizedName() {
        // given
        Keyword leather = persistKeyword("Pelle");
        Keyword unknown = persistKeyword("낯선 말");
        insertConcept(1L, "leather", "ACTIVE");
        insertExpression(11L, 1L, "it", "pelle", "ACTIVE");

        // when
        var names = keywordConceptRepository.findConceptNames(List.of(leather.getId(), unknown.getId()));

        // then
        assertThat(names).containsExactlyEntriesOf(Map.of(leather.getId(), "leather"));
    }

    @Test
    @DisplayName("한 표기가 두 개념에 걸리면 어느 쪽 이름도 붙이지 않는다")
    void skipsAmbiguousExpression() {
        // given
        Keyword dior = persistKeyword("크리스찬 디올");
        insertConcept(2L, "Christian Dior", "ACTIVE");
        insertConcept(3L, "Dior", "ACTIVE");
        insertExpression(21L, 2L, "ko", "크리스찬 디올", "ACTIVE");
        insertExpression(22L, 3L, "ko", "크리스찬 디올", "ACTIVE");

        // when & then
        assertThat(keywordConceptRepository.findConceptNames(List.of(dior.getId()))).isEmpty();
    }

    @Test
    @DisplayName("거절된 표현과 활성이 아닌 개념은 잇지 않는다")
    void ignoresInactiveRows() {
        // given
        Keyword rejected = persistKeyword("룩");
        Keyword merged = persistKeyword("청바지");
        insertConcept(4L, "look", "ACTIVE");
        insertConcept(5L, "jeans", "MERGED");
        insertExpression(41L, 4L, "ko", "룩", "REJECTED");
        insertExpression(51L, 5L, "ko", "청바지", "ACTIVE");

        // when & then
        assertThat(keywordConceptRepository.findConceptNames(
                List.of(rejected.getId(), merged.getId()))).isEmpty();
    }

    @Test
    @DisplayName("원문이 영어 표현이면 이름을 붙이지 않는다. 여러 언어에 걸려도 하나가 영어면 같다")
    void skipsEnglishExpression() {
        // given
        Keyword accessories = persistKeyword("accessories");
        Keyword toryBurch = persistKeyword("Tory Burch");
        insertConcept(6L, "accessory", "ACTIVE");
        insertConcept(7L, "Tory Burch LLC", "ACTIVE");
        insertExpression(61L, 6L, "en", "accessories", "ACTIVE");
        insertExpression(71L, 7L, "en", "tory burch", "ACTIVE");
        insertExpression(72L, 7L, "fr", "tory burch", "ACTIVE");

        // when & then
        assertThat(keywordConceptRepository.findConceptNames(
                List.of(accessories.getId(), toryBurch.getId()))).isEmpty();
    }

    @Test
    @DisplayName("한국어로 찾든 영어로 찾든 같은 개념의 트렌드 키워드 하나를 한국어 이름으로 돌려준다")
    void searchesByConceptInAnyLanguage() {
        // given
        Keyword english = persistKeyword("trench coat");
        persistKeyword("트렌치코트");
        entityManager.persist(new Trend(english, SEARCH_END));
        insertConcept(8L, "trench coat", "트렌치코트", "ACTIVE");
        insertExpression(81L, 8L, "en", "trench coat", "ACTIVE");
        insertExpression(82L, 8L, "ko", "트렌치코트", "ACTIVE");

        // when & then
        for (String query : List.of("트렌치", "trench", "트렌치코트")) {
            assertThat(search(query)).containsExactly(
                    new KeywordConceptRepository.SearchHit(english.getId(), "트렌치코트"));
        }
    }

    @Test
    @DisplayName("개념이 없는 키워드는 개념 결과 뒤에 원문 이름으로 붙는다")
    void listsKeywordsWithoutConceptLast() {
        // given
        Keyword stray = persistKeyword("트렌치코트와");
        Keyword english = persistKeyword("trench coat");
        insertConcept(9L, "trench coat", "트렌치코트", "ACTIVE");
        insertExpression(91L, 9L, "en", "trench coat", "ACTIVE");
        insertExpression(92L, 9L, "ko", "트렌치코트", "ACTIVE");

        // when & then
        assertThat(search("트렌치코트")).containsExactly(
                new KeywordConceptRepository.SearchHit(english.getId(), "트렌치코트"),
                new KeywordConceptRepository.SearchHit(stray.getId(), null));
    }

    @Test
    @DisplayName("어느 언어로 뽑힌 키워드든 개념의 한국어 이름을 붙이고, 이름이 없거나 모호하거나 패션이 아니면 뺀다")
    void findsKoreanNames() {
        // given
        Keyword pelle = persistKeyword("Pelle");
        Keyword cuir = persistKeyword("cuir");
        Keyword unnamed = persistKeyword("tulle");
        Keyword ambiguous = persistKeyword("크리스찬 디올");
        Keyword develop = new Keyword("pelle", Domain.DEVELOP);
        entityManager.persist(develop);
        insertConcept(10L, "leather", "가죽", "ACTIVE");
        insertConcept(11L, "tulle", null, "ACTIVE");
        insertConcept(12L, "Christian Dior", "크리스찬 디올", "ACTIVE");
        insertConcept(13L, "Dior", "디올", "ACTIVE");
        insertExpression(101L, 10L, "it", "pelle", "ACTIVE");
        insertExpression(102L, 10L, "fr", "cuir", "ACTIVE");
        insertExpression(111L, 11L, "en", "tulle", "ACTIVE");
        insertExpression(121L, 12L, "ko", "크리스찬 디올", "ACTIVE");
        insertExpression(131L, 13L, "ko", "크리스찬 디올", "ACTIVE");

        // when
        var names = keywordConceptRepository.findKoreanNames(List.of(
                pelle.getId(), cuir.getId(), unnamed.getId(), ambiguous.getId(), develop.getId()));

        // then
        assertThat(names).containsExactlyInAnyOrderEntriesOf(Map.of(
                pelle.getId(), "가죽", cuir.getId(), "가죽"));
    }

    private static final OffsetDateTime SEARCH_END = OffsetDateTime.parse("2026-08-31T00:00:00+09:00");

    private List<KeywordConceptRepository.SearchHit> search(String query) {
        return keywordConceptRepository.search(
                query, null, SEARCH_END.minusDays(1), SEARCH_END, 0, 20).orElseThrow();
    }

    private void insertConcept(long id, String canonicalName, String displayKo, String status) {
        entityManager.createNativeQuery(
                        "insert into pl_concept (id, canonical_name, display_ko, status) values (?1, ?2, ?3, ?4)")
                .setParameter(1, id)
                .setParameter(2, canonicalName)
                .setParameter(3, displayKo)
                .setParameter(4, status)
                .executeUpdate();
    }

    private Keyword persistKeyword(String name) {
        Keyword keyword = new Keyword(name, Domain.FASHION);
        entityManager.persist(keyword);
        entityManager.flush();
        return keyword;
    }

    private void insertConcept(long id, String canonicalName, String status) {
        entityManager.createNativeQuery(
                        "insert into pl_concept (id, canonical_name, status) values (?1, ?2, ?3)")
                .setParameter(1, id)
                .setParameter(2, canonicalName)
                .setParameter(3, status)
                .executeUpdate();
    }

    private void insertExpression(long id, long conceptId, String lang, String normalized, String status) {
        entityManager.createNativeQuery(
                        "insert into pl_concept_expression (id, concept_id, lang, normalized, status) "
                                + "values (?1, ?2, ?3, ?4, ?5)")
                .setParameter(1, id)
                .setParameter(2, conceptId)
                .setParameter(3, lang)
                .setParameter(4, normalized)
                .setParameter(5, status)
                .executeUpdate();
    }
}
