package io.github.olgastarikova.ateliershop.dto.product;

/** A time in days, e.g. "will be sewn within 7–14 days"; the frontend builds the text. */
public record DaysRangeDto(int min, int max) {

    /** Null if the range is not set. */
    public static DaysRangeDto of(Integer min, Integer max) {
        return min == null || max == null ? null : new DaysRangeDto(min, max);
    }
}
