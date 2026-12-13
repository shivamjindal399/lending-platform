package com.lending.kyc.matching;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.text.similarity.JaroWinklerSimilarity;
import org.springframework.stereotype.Component;

/**
 * Fuzzy name comparison, returning a score from 0 (different) to 1 (same).
 *
 * 1. Normalise: upper case, strip accents and punctuation, drop titles (MR, MRS, DR...).
 * 2. Compare with Jaro-Winkler (good at typos and small differences in short strings).
 * 3. Also compare with the words sorted, so "SHARMA RAHUL" matches "RAHUL SHARMA".
 * The higher of the two scores wins.
 */
@Component
public class NameMatcher {

    private static final Set<String> TITLES = Set.of("MR", "MRS", "MS", "MISS", "DR", "SHRI", "SMT", "KUMARI");
    private final JaroWinklerSimilarity similarity = new JaroWinklerSimilarity();

    public double score(String a, String b) {
        String left = normalise(a);
        String right = normalise(b);
        if (left.isEmpty() || right.isEmpty()) {
            return 0.0;
        }
        double direct = similarity.apply(left, right);
        double sorted = similarity.apply(sortWords(left), sortWords(right));
        return round(Math.max(direct, sorted));
    }

    static String normalise(String name) {
        if (name == null) {
            return "";
        }
        String ascii = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String cleaned = ascii.toUpperCase(Locale.ROOT).replaceAll("[^A-Z ]", " ");
        return Arrays.stream(cleaned.trim().split("\\s+"))
                .filter(word -> !word.isEmpty() && !TITLES.contains(word))
                .collect(Collectors.joining(" "));
    }

    private static String sortWords(String name) {
        return Arrays.stream(name.split(" ")).sorted().collect(Collectors.joining(" "));
    }

    private static double round(double value) {
        return Math.round(value * 10_000) / 10_000.0;
    }
}
