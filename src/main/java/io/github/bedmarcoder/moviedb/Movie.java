package io.github.bedmarcoder.moviedb;

import java.math.BigDecimal;

import java.util.LinkedHashSet;
import java.util.Set;

// One movie, i.e. one row of the CSV
public class Movie {

    // Fixed column positions in the CSV, so if the column order ever
    // changes only these constants need to be updated
    private static final int COL_ID = 0;
    private static final int COL_TITLE = 1;
    private static final int COL_ORIGINAL_TITLE = 2;
    private static final int COL_YEAR = 3;
    private static final int COL_GENRE = 4;
    private static final int COL_DURATION = 5;
    private static final int COL_COUNTRY = 6;
    private static final int COL_LANGUAGE = 7;
    private static final int COL_DIRECTOR = 8;
    private static final int COL_ACTOR = 9;
    private static final int COL_DESCRIPTION = 10;
    private static final int COL_AVG_VOTE = 11;
    private static final int COL_VOTES = 12;
    private static final int COL_BUDGET = 13;

    // Movie data. The fields are final so every value must be provided in the
    // constructor and the object stays a fixed snapshot of the CSV row
    private final String imdbCode;
    private final String title;
    private final String originalTitle;
    private final int releaseYear;
    private final int duration;
    private final String country;
    private final String language;
    private final String description;
    private final BigDecimal avgVote;
    private final int votes;
    private final BigDecimal budget;
    private final Set<String> genres;
    private final Set<String> directors;
    private final Set<String> actors;

    // Builds a movie from values that are already converted to their types
    public Movie(String imdbCode, String title, String originalTitle, int releaseYear, int duration,
            String country, String language, String description, BigDecimal avgVote, int votes,
            BigDecimal budget, Set<String> genres, Set<String> directors, Set<String> actors) {
        this.imdbCode = imdbCode;
        this.title = title;
        this.originalTitle = originalTitle;
        this.releaseYear = releaseYear;
        this.duration = duration;
        this.country = country;
        this.language = language;
        this.description = description;
        this.avgVote = avgVote;
        this.votes = votes;
        this.budget = budget;
        this.genres = genres;
        this.directors = directors;
        this.actors = actors;
    }

    // Converts the text fields of a CSV row into the types the constructor expects
    public static Movie fromRow(String[] f) {
        return new Movie(
                f[COL_ID].trim(),
                f[COL_TITLE].trim(),
                f[COL_ORIGINAL_TITLE].trim(),
                Integer.parseInt(f[COL_YEAR].trim()),
                Integer.parseInt(f[COL_DURATION].trim()),
                textOrNull(f[COL_COUNTRY]),
                textOrNull(f[COL_LANGUAGE]),
                textOrNull(f[COL_DESCRIPTION]),
                new BigDecimal(f[COL_AVG_VOTE].trim()),
                Integer.parseInt(f[COL_VOTES].trim()),
                new BigDecimal(f[COL_BUDGET].trim()),
                splitList(f[COL_GENRE]),
                splitList(f[COL_DIRECTOR]),
                splitList(f[COL_ACTOR]));
    }

    // Returns null if the text is null, empty or only whitespace; otherwise the trimmed text
    private static String textOrNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    // Splits on commas, trims each name, skips empty ones and removes duplicates
    // while keeping the order. A LinkedHashSet gives the "no duplicates" behaviour
    // of a HashSet and also preserves insertion order
    private static Set<String> splitList(String s) {
        Set<String> result = new LinkedHashSet<>();
        if (s == null || s.isBlank()) {
            return result;
        }
        for (String part : s.split(",")) {
            String name = part.trim();
            if (!name.isEmpty()) {
                result.add(name);
            }
        }
        return result;
    }

    public String getImdbCode() {
        return imdbCode;
    }

    public String getTitle() {
        return title;
    }

    public String getOriginalTitle() {
        return originalTitle;
    }

    public int getReleaseYear() {
        return releaseYear;
    }

    public int getDuration() {
        return duration;
    }

    public String getCountry() {
        return country;
    }

    public String getLanguage() {
        return language;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getAvgVote() {
        return avgVote;
    }

    public int getVotes() {
        return votes;
    }

    public BigDecimal getBudget() {
        return budget;
    }

    public Set<String> getGenres() {
        return genres;
    }

    public Set<String> getDirectors() {
        return directors;
    }

    public Set<String> getActors() {
        return actors;
    }

    @Override
    public String toString() {
        return "Movie{" + imdbCode + ", \"" + title + "\", " + releaseYear
                + ", genres=" + genres.size()
                + ", directors=" + directors.size()
                + ", actors=" + actors.size() + "}";
    }
}
