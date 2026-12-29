/*********************************************************************
* Copyright (c) 2019 Jeremie Bresson
*
* This program and the accompanying materials are made
* available under the terms of the Eclipse Public License 2.0
* which is available at https://www.eclipse.org/legal/epl-2.0/
*
* SPDX-License-Identifier: EPL-2.0
**********************************************************************/
package fr.jmini.asciidoctorj.filelogger;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.UUID;

import org.asciidoctor.Asciidoctor;
import org.asciidoctor.Asciidoctor.Factory;
import org.asciidoctor.Options;
import org.asciidoctor.SafeMode;
import org.asciidoctor.ast.Cursor;
import org.asciidoctor.log.LogRecord;
import org.asciidoctor.log.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class FileLoggerTest {

    private static final String ADOC_FILE = "src/test/resources/test.adoc";

    @Test
    public void testLogger() throws Exception {
        TestLogger logHandler = new TestLogger();

        Asciidoctor asciidoctor = Factory.create();
        asciidoctor.registerLogHandler(logHandler);
        HashMap<String, Object> attributes = new java.util.HashMap<String, Object>();
        attributes.put("attribute-missing", "warn");

        Options options = createOptions();
        options.setSafe(SafeMode.UNSAFE);
        options.setAttributes(attributes);
        options.setToFile(false);
        String html = asciidoctor.convertFile(new File(ADOC_FILE), options);

        Path path = Paths.get(ADOC_FILE)
                .toAbsolutePath();

        assertThat(html).isNotEmpty();

        assertThat(logHandler.getEntries()).containsExactly(
                "{\"fileName\":\"" + path + "\",\"lineStart\":3,\"message\":\"list item index: expected 1, got 8\",\"category\":\"Asciidoctor\",\"severity\":\"HIGH\"}\n",
                "{\"fileName\":\"" + path + "\",\"lineStart\":4,\"message\":\"list item index: expected 2, got 5\",\"category\":\"Asciidoctor\",\"severity\":\"HIGH\"}\n",
                "{\"message\":\"skipping reference to missing attribute: bla\",\"category\":\"Asciidoctor\",\"severity\":\"HIGH\"}\n");
    }

    @Test
    public void testDefaultLogPath() {
        Path defaultPath = Paths.get("build/asciidoctor.log");
        assertThat(FileLogger.resolveLogPath(null)).isEqualTo(defaultPath);
        assertThat(FileLogger.resolveLogPath("  ")).isEqualTo(defaultPath);
    }

    @Test
    public void testConfiguredLogPath(@TempDir Path tempDir) {
        Path relative = Paths.get("reports", "build warnings.log");
        Path absolute = tempDir.resolve(relative);
        assertThat(FileLogger.resolveLogPath(relative.toString())).isEqualTo(relative);
        assertThat(FileLogger.resolveLogPath(absolute.toString())).isEqualTo(absolute);
    }

    @Test
    public void testLogFileWithoutParentDirectory() throws Exception {
        Path logFile = FileLogger.resolveLogPath("asciidoctor-" + UUID.randomUUID() + ".log");
        try {
            new FileLogger(logFile);
            assertThat(Files.readAllLines(logFile)).hasSize(1);
        } finally {
            Files.deleteIfExists(logFile);
        }
    }

    @Test
    public void testParentDirectoryIsCreated(@TempDir Path tempDir) throws Exception {
        Path logFile = tempDir.resolve("build/asciidoctor.log");

        FileLogger logger = new FileLogger(logFile);
        logger.log(new LogRecord(Severity.WARN, "some message"));

        assertThat(logFile).exists();
        assertThat(Files.readAllLines(logFile)).hasSize(2)
                .last()
                .isEqualTo("{\"message\":\"some message\",\"category\":\"Asciidoctor\",\"severity\":\"HIGH\"}");
    }

    @Test
    public void testExampleOutput() throws Exception {
        TestLogger logHandler = new TestLogger();
        Cursor cursor1 = new TestCursor(5, null, null, "/tmp/file.adoc");
        LogRecord record1 = new LogRecord(Severity.ERROR, cursor1, "include file not found: /tmp/other.adoc");
        logHandler.log(record1);

        Cursor cursor2 = new TestCursor(7, null, null, "/tmp/file.adoc");
        LogRecord record2 = new LogRecord(Severity.WARN, cursor2, "list item index: expected 1, got 8");
        logHandler.log(record2);

        LogRecord record3 = new LogRecord(Severity.WARN, "skipping reference to missing attribute: bla");
        logHandler.log(record3);

        String content = FileLogger.getCommentHeader("2019-09-04T11:10:32.126Z") + String.join("", logHandler.getEntries());

        Path exampleLogPath = Paths.get(getClass()
                .getClassLoader()
                .getResource("example-log.txt")
                .toURI());
        String expectedContent = new String(Files.readAllBytes(exampleLogPath));

        assertThat(content).isEqualTo(expectedContent);
    }

    /**
     * Creates the options with any version of AsciidoctorJ: the constructor is not public since the version 3, and 'builder()' is new in the version 2.5.
     */
    private static Options createOptions() {
        try {
            try {
                Object builder = Options.class.getMethod("builder")
                        .invoke(null);
                return (Options) builder.getClass()
                        .getMethod("build")
                        .invoke(builder);
            } catch (NoSuchMethodException e) {
                return Options.class.getConstructor()
                        .newInstance();
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not create the options", e);
        }
    }
}
