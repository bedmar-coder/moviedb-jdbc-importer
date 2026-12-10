package io.github.bedmarcoder.moviedb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

class MovieTest {

    // Builds a 14-column CSV row in the same order as the dataset header:
    // ID;TITULO;TITULO_ORIGINAL;YEAR;GENERO;DURACION;PAIS;LANGUAGE;DIRECTOR;ACTOR;
    // DESCRIPCION;AVGVOTE;VOTOS;PRESUPUESTO
    private static String[] row(String country, String language, String genres,
            String directors, String actors, String description) {
        return new String[] {
                " tt0133093 ", " The Matrix ", "The Matrix", " 1999 ", genres, " 136 ",
                country, language, directors, actors, description, " 8.7 ", " 1554261 ", " 1526000 "
        };
    }

    @Test
    void parsesTypedFields() {
        Movie m = Movie.fromRow(row("USA", "English", "Action, Sci-Fi",
                "Lana Wachowski, Lilly Wachowski", "Keanu Reeves", "A hacker learns the truth."));

        assertEquals("tt0133093", m.getImdbCode());
        assertEquals("The Matrix", m.getTitle());
        assertEquals("The Matrix", m.getOriginalTitle());
        assertEquals(1999, m.getReleaseYear());
        assertEquals(136, m.getDuration());
        assertEquals(new BigDecimal("8.7"), m.getAvgVote());
        assertEquals(1554261, m.getVotes());
        assertEquals(new BigDecimal("1526000"), m.getBudget());
    }

    @Test
    void emptyFieldsBecomeNull() {
        Movie m = Movie.fromRow(row("", "   ", "Drama", "Someone", "Someone Else", ""));

        assertNull(m.getCountry());
        assertNull(m.getLanguage());
        assertNull(m.getDescription());
    }

    @Test
    void textFieldsAreTrimmed() {
        Movie m = Movie.fromRow(row("  Spain ", " Spanish ", "Drama", "X", "Y", "  Some text.  "));

        assertEquals("Spain", m.getCountry());
        assertEquals("Spanish", m.getLanguage());
        assertEquals("Some text.", m.getDescription());
    }

    @Test
    void namesAreTrimmed() {
        Movie m = Movie.fromRow(row("USA", "English", "  Action ,Sci-Fi  ",
                " Lana Wachowski ,  Lilly Wachowski", "  Keanu Reeves,Laurence Fishburne  ", "x"));

        assertEquals(List.of("Action", "Sci-Fi"), List.copyOf(m.getGenres()));
        assertEquals(List.of("Lana Wachowski", "Lilly Wachowski"), List.copyOf(m.getDirectors()));
        assertEquals(List.of("Keanu Reeves", "Laurence Fishburne"), List.copyOf(m.getActors()));
    }

    @Test
    void duplicatedNamesAreRemovedKeepingOriginalOrder() {
        Movie m = Movie.fromRow(row("USA", "English", "Drama, Comedy, Drama",
                "B Director, A Director, B Director",
                "Zoe Actor, Adam Actor, Zoe Actor, Mia Actor, Adam Actor", "x"));

        assertEquals(List.of("Drama", "Comedy"), List.copyOf(m.getGenres()));
        assertEquals(List.of("B Director", "A Director"), List.copyOf(m.getDirectors()));
        assertEquals(List.of("Zoe Actor", "Adam Actor", "Mia Actor"), List.copyOf(m.getActors()));
    }

    @Test
    void emptyNamesAreSkippedAndEmptyListsGiveEmptySets() {
        Movie m = Movie.fromRow(row("USA", "English", "Drama, , ,Comedy,", "", "  ", "x"));

        assertEquals(List.of("Drama", "Comedy"), List.copyOf(m.getGenres()));
        assertTrue(m.getDirectors().isEmpty());
        assertTrue(m.getActors().isEmpty());
    }
}
