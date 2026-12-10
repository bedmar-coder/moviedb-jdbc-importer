package io.github.bedmarcoder.moviedb;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;

public class Main {

    private static final String DEFAULT_CSV_PATH = "resources/IMDb_movies_limpio.csv";

    public static void main(String[] args) {
        // Optional first argument: path to the CSV file
        Path csvPath = Path.of(args.length > 0 ? args[0] : DEFAULT_CSV_PATH);

        // Check the file before connecting, so a wrong path never touches the database
        if (!Files.isRegularFile(csvPath)) {
            System.err.println("CSV file not found: " + csvPath.toAbsolutePath());
            System.err.println("Put the full dataset at " + DEFAULT_CSV_PATH
                    + " or pass a path as the first argument, e.g. resources/sample_movies.csv");
            return;
        }

        try {
            // Shared connection: it is closed in the finally block
            Connection con = DatabaseConnection.getConnection();
            MovieImporter importer = new MovieImporter(con);

            System.out.println("Emptying database ...");
            long start = System.nanoTime();
            importer.truncateAll();
            System.out.println("Database emptied (" + secondsSince(start) + " s)");

            System.out.println("Importing CSV: " + csvPath + " ...");
            start = System.nanoTime();
            importer.importCsv(csvPath);
            System.out.println("Import finished (" + secondsSince(start) + " s)");

            importer.printSummary();

            System.out.println();
            MovieQueries queries = new MovieQueries(con);
            queries.genreBetweenYears("Sci-Fi", 1990, 1999);
            queries.moviesByTitle("Matrix");
            queries.prolificDirectors(10);
            queries.actorPair("Javier Bardem", "Penélope Cruz");
            queries.bestByCountry("Spain", 10000, 10);

        } catch (IllegalStateException e) {
            // Configuration problem (e.g. missing db.properties): the message is enough
            System.err.println("Error: " + e.getMessage());
        } catch (SQLException | IOException e) {
            printError(e);
        } finally {
            try {
                DatabaseConnection.close();
            } catch (SQLException e) {
                printError(e);
            }
        }
    }

    // Seconds elapsed since 'start' (a nanoTime value), with two decimals
    // in the default locale format
    private static String secondsSince(long start) {
        double seconds = (System.nanoTime() - start) / 1_000_000_000.0;
        return String.format("%.2f", seconds);
    }

    // Prints the message and the full stack trace (including the cause, if any).
    // Shared by the two catch blocks to avoid repeating the same code.
    // Uses the error stream instead of standard output
    private static void printError(Exception e) {
        System.err.println("Error: " + e.getMessage());
        e.printStackTrace();
    }
}
