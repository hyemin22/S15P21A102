package com.forever102.trend.service;

import com.forever102.member.domain.Domain;
import com.forever102.trend.domain.AnalysisPeriod;
import com.forever102.trend.domain.AnalysisWindow;
import com.forever102.trend.domain.Keyword;
import com.forever102.trend.domain.KeywordMetric;
import com.forever102.trend.domain.Trend;
import com.forever102.trend.dto.KeywordSearchResponse;
import com.forever102.trend.repository.KeywordConceptRepository;
import com.forever102.trend.repository.KeywordMetricRepository;
import com.forever102.trend.repository.KeywordRepository;
import com.forever102.trend.repository.TrendRepository;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class KeywordService {

    private final KeywordRepository keywordRepository;
    private final TrendRepository trendRepository;
    private final KeywordMetricRepository keywordMetricRepository;
    private final KeywordConceptRepository keywordConceptRepository;
    private final Clock trendClock;

    public KeywordSearchResponse search(String query, Domain domain, int page, int size) {
        String normalizedQuery = query.strip().toLowerCase(Locale.ROOT);
        AnalysisWindow window = AnalysisWindow.completed(AnalysisPeriod.HOURS_24, trendClock);
        // 한 개를 더 받아 다음 쪽이 있는지 본다.
        var hits = keywordConceptRepository.search(normalizedQuery, domain,
                window.getRecentStart(), window.getRecentEnd(), page * size, size + 1);
        if (hits.isEmpty()) {
            var keywords = keywordRepository.searchByName(
                    normalizedQuery, domain, PageRequest.of(page, size));
            return KeywordSearchResponse.from(keywords.getContent(), Map.of(),
                    trendsOf(keywords.getContent()), metricsOf(keywords.getContent(), window),
                    keywords.getNumber(), keywords.getSize(), keywords.hasNext());
        }

        List<KeywordConceptRepository.SearchHit> pageHits = hits.get().stream().limit(size).toList();
        Map<Long, Keyword> keywordsById = keywordRepository.findAllById(
                        pageHits.stream().map(KeywordConceptRepository.SearchHit::keywordId).toList())
                .stream().collect(Collectors.toMap(Keyword::getId, Function.identity()));
        List<Keyword> keywords = pageHits.stream().map(hit -> keywordsById.get(hit.keywordId())).toList();
        Map<Long, String> names = pageHits.stream()
                .filter(hit -> hit.name() != null && !hit.name().isBlank())
                .collect(Collectors.toMap(KeywordConceptRepository.SearchHit::keywordId,
                        KeywordConceptRepository.SearchHit::name));
        return KeywordSearchResponse.from(keywords, names, trendsOf(keywords), metricsOf(keywords, window),
                page, size, hits.get().size() > size);
    }

    private Map<Long, Trend> trendsOf(List<Keyword> keywords) {
        if (keywords.isEmpty()) {
            return Map.of();
        }
        return trendRepository.findByKeywordIdIn(keywords.stream().map(Keyword::getId).toList()).stream()
                .collect(Collectors.toMap(trend -> trend.getKeyword().getId(), Function.identity()));
    }

    private Map<Long, KeywordMetric> metricsOf(List<Keyword> keywords, AnalysisWindow window) {
        if (keywords.isEmpty()) {
            return Map.of();
        }
        return keywordMetricRepository
                .findByKeywordIdInAndPeriodAndPeriodStartAndPeriodEnd(
                        keywords.stream().map(Keyword::getId).toList(), AnalysisPeriod.HOURS_24,
                        window.getRecentStart(), window.getRecentEnd()).stream()
                .collect(Collectors.toMap(metric -> metric.getKeyword().getId(), Function.identity()));
    }
}
