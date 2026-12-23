
package com.poc.financebatch;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Properties;

public class FinanceReportApplication {

    private static final String SQL = """
            SELECT
                id,
                claim_number,
                title,
                status,
                total_amount,
                currency,
                submitted_at,
                created_at
            FROM expense_claims
            WHERE status <> 'DRAFT'
            ORDER BY created_at DESC
            """;

    private static final DateTimeFormatter FILE_TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
                    .withZone(ZoneOffset.UTC);

    public static void main(String[] args) throws Exception {
        String host = getEnv("DATABASE_HOST", "localhost");
        String port = getEnv("DATABASE_PORT", "5432");
        String database = getEnv("DATABASE_NAME", "expense_management");
        String username = getEnv("DATABASE_USERNAME", "postgres");
        String password = requiredEnv("DATABASE_PASSWORD");

        Path outputDirectory = Path.of(
                getEnv("REPORT_OUTPUT_DIR", "./reports")
        ).toAbsolutePath().normalize();

        Files.createDirectories(outputDirectory);

        String jdbcUrl = "jdbc:postgresql://" + host + ":" + port + "/"
                + database
                + "?connectTimeout=10&socketTimeout=60&tcpKeepAlive=true"
                + "&ApplicationName=finance-batch-service";

        Properties properties = new Properties();
        properties.setProperty("user", username);
        properties.setProperty("password", password);

        System.out.println("Finance batch job started.");
        System.out.println("Database host: " + host);
        System.out.println("Database: " + database);
        System.out.println("Report directory: " + outputDirectory);

        try (Connection connection =
                     DriverManager.getConnection(jdbcUrl, properties)) {

            connection.setReadOnly(true);

            generateReport(connection, outputDirectory);
        }

        System.out.println("Finance batch job completed successfully.");
    }

    private static void generateReport(
            Connection connection,
            Path outputDirectory
    ) throws SQLException, IOException {

        String timestamp = FILE_TIMESTAMP.format(Instant.now());

        Path reportFile = outputDirectory.resolve(
                "finance-claims-" + timestamp + ".csv"
        );

        Path temporaryFile = Files.createTempFile(
                outputDirectory,
                ".finance-report-",
                ".tmp"
        );

        boolean reportCreated = false;
        int rowCount = 0;

        try {
            try (Statement statement = connection.createStatement()) {
                statement.setFetchSize(500);

                try (ResultSet resultSet = statement.executeQuery(SQL);
                     BufferedWriter writer = Files.newBufferedWriter(
                             temporaryFile,
                             StandardCharsets.UTF_8
                     )) {

                    writeCsvRow(writer,
                            "claim_id",
                            "claim_number",
                            "title",
                            "status",
                            "total_amount",
                            "currency",
                            "submitted_at",
                            "created_at"
                    );

                    while (resultSet.next()) {
                        writeCsvRow(writer,
                                resultSet.getString("id"),
                                resultSet.getString("claim_number"),
                                resultSet.getString("title"),
                                resultSet.getString("status"),
                                resultSet.getString("total_amount"),
                                resultSet.getString("currency"),
                                resultSet.getString("submitted_at"),
                                resultSet.getString("created_at")
                        );

                        rowCount++;
                    }
                }
            }

            try {
                Files.move(
                        temporaryFile,
                        reportFile,
                        StandardCopyOption.ATOMIC_MOVE
                );
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporaryFile, reportFile);
            }

            reportCreated = true;

        } finally {
            if (!reportCreated) {
                Files.deleteIfExists(temporaryFile);
            }
        }

        System.out.println("Report generated: " + reportFile);
        System.out.println("Claims included: " + rowCount);
    }

    private static void writeCsvRow(
            BufferedWriter writer,
            String... values
    ) throws IOException {

        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                writer.write(',');
            }

            String value = values[i] == null ? "" : values[i];

            writer.write('"');
            writer.write(value.replace("\"", "\"\""));
            writer.write('"');
        }

        writer.newLine();
    }

    private static String getEnv(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);

        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "Required environment variable is missing: " + name
            );
        }

        return value;
    }
}
