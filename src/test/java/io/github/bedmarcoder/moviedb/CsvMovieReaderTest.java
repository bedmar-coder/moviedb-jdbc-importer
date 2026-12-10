package io.github.bedmarcoder.moviedb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class CsvMovieReaderTest {

    // Surefire runs the tests from the project root
    private static final Path SAMPLE = Path.of("resources/sample_movies.csv");

    private static List<Movie> readAll() throws IOException {
        List<Movie> movies = new ArrayList<>();
        try (CsvMovieReader reader = new CsvMovieReader(SAMPLE)) {
            Movie m;
            while ((m = reader.readNext()) != null) {
                movies.add(m);
            }
        }
        return movies;
    }

    @Test
    void readsAllSampleMoviesSkippingTheHeader() throws IOException {
        List<Movie> movies = readAll();

        assertEquals(100, movies.size());
        assertEquals("tt0012494", movies.get(0).getImdbCode());
        assertEquals("Der müde Tod", movies.get(0).getTitle());
        assertEquals("tt0139499", movies.get(99).getImdbCode());
    }

    @Test
    void readNextReturnsNullAtTheEnd() throws IOException {
        try (CsvMovieReader reader = new CsvMovieReader(SAMPLE)) {
            for (int i = 0; i < 100; i++) {
                assertNotNull(reader.readNext());
            }
            assertNull(reader.readNext());
        }
    }

    @Test
    void semicolonInsideQuotedFieldIsParsedCorrectly() throws IOException {
        // tt0259944 has a description with ';' inside a quoted field. If it were split
        // on ';', the columns after it would shift and the numeric fields would be wrong
        Movie m = readAll().stream()
                .filter(x -> x.getImdbCode().equals("tt0259944"))
                .findFirst()
                .orElseThrow();

        assertEquals("Copacabana Mon Amour", m.getTitle());
        assertEquals("The saga of some Copacabana dwellers: Sônia Silk, a prostitute also known as "
                + "Miss Prado Júnior and Peroxide Beast; her gay brother, addicted to smelling his "
                + "boss's underwear; and Mr. Grillo, the boss.", m.getDescription());
        assertEquals(new BigDecimal("6.9"), m.getAvgVote());
        assertEquals(131, m.getVotes());
        assertEquals(new BigDecimal("1249000"), m.getBudget());
    }
}
