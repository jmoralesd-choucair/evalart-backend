package com.evalart.franchises.admin.view;

import java.time.Duration;
import java.util.List;

public record IndexRow(String name, String keys, boolean unique, Ttl ttl) {

    public record Ttl(long amount, String unit) {

        private static final List<Unit> LARGEST_FIRST = List.of(
                new Unit("days", Duration.ofDays(1)),
                new Unit("hours", Duration.ofHours(1)),
                new Unit("minutes", Duration.ofMinutes(1)));

        public static Ttl of(Duration expireAfter) {
            long seconds = expireAfter.toSeconds();
            return LARGEST_FIRST.stream()
                    .filter(unit -> seconds >= unit.seconds() && seconds % unit.seconds() == 0)
                    .findFirst()
                    .map(unit -> new Ttl(seconds / unit.seconds(), unit.name()))
                    .orElse(new Ttl(seconds, "seconds"));
        }

        private record Unit(String name, long seconds) {

            Unit(String name, Duration duration) {
                this(name, duration.toSeconds());
            }
        }
    }
}
