package io.github.bedmarcoder.moviedb;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.opencsv.CSVParser;
import com.opencsv.CSVParserBuilder;
import com.opencsv.CSVReader;
import com.opencsv.CSVReaderBuilder;
import com.opencsv.exceptions.CsvValidationException;

// Implementing AutoCloseable lets this class be used in a
// try-with-resources block so it is closed automatically
public class CsvMovieReader implements AutoCloseable {

    private static final char SEPARATOR = ';';

    private final CSVReader csv;

    public CsvMovieReader(Path path) throws IOException {
        CSVParser parser = new CSVParserBuilder()
                .withSeparator(SEPARATOR)
                .build();
        this.csv = new CSVReaderBuilder(Files.newBufferedReader(path, StandardCharsets.UTF_8))
                .withCSVParser(parser)
                .withSkipLines(1) // skip the header
                .build();
    }

    // Reads the next row and converts it into a Movie
    // Returns null when there are no rows left
    public Movie readNext() throws IOException {
        String[] row;
        try {
            row = csv.readNext();
        } catch (CsvValidationException e) {
            throw new IOException("Invalid row in the CSV file", e);
        }
        if (row == null) {
            return null;
        }
        return Movie.fromRow(row);
    }

    @Override
    public void close() throws IOException {
        csv.close();
    }
}
