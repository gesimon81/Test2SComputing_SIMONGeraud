package reader;


import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import model.DataLog;
import model.SensorName;

/**
 * Testing the reading data from CSV file and the parsing into DataLog object 
 */
public class CSVDataReaderTest {
	
	@TempDir
    Path tempDir;

    private Path csvPath;
    private CSVDataReader reader;

    private static final String HEADER = "horodatage,capteur,valeur,controle";

    private static final String VALID_LOG = "03:12:00.000,PUIS,30.0,1114";

	@BeforeEach
	void setUp() throws Exception {
		csvPath = tempDir.resolve("test.csv");
        createReader(VALID_LOG);
	}

	@AfterEach
	void tearDown() throws Exception {
		if (reader != null) {
			reader.close();
        }
	}
	
	/**
     * Creates a new CSV file and reader for each test.
     */
    private void createReader(String... logs) throws IOException {

        StringBuilder content = new StringBuilder(HEADER)
                .append(System.lineSeparator());

        for (String log : logs) {
            content.append(log)
                   .append(System.lineSeparator());
        }

        Files.writeString(csvPath, content);

        reader = new CSVDataReader(csvPath.toString());
    }

    @Test
    void shouldParseAllFourAttributes() throws IOException {
        Optional<DataLog> result = reader.readNext();

        assertTrue(result.isPresent());

        DataLog log = result.get();

        assertAll(
            () -> assertEquals(LocalTime.of(3, 12, 0), log.timestamp()),
            () -> assertEquals(SensorName.PUIS, log.sensor()),
            () -> assertEquals(30.0, log.value()),
            () -> assertEquals(1114, log.control())
        );
    }
    
    @Test
    void shouldReturnOriginalLine() throws IOException {
        DataLog log = reader.readNext().orElseThrow();

        assertEquals(VALID_LOG, log.log());
    }

    @Test
    void shouldReturnEmptyAtEndOfFile() throws IOException {
        assertTrue(reader.readNext().isPresent());
        assertTrue(reader.readNext().isEmpty());
    }
    
    @Test
    void shouldReturnNullForMalformedTimestamp() throws IOException {
        reader.close();
        createReader("INVALID,PUIS,30.0,1125");

        DataLog log = reader.readNext().orElseThrow();

        assertNull(log.timestamp());
        assertEquals(SensorName.PUIS, log.sensor());
        assertEquals(30.0, log.value());
        assertEquals(1125, log.control());
    }

    @Test
    void shouldReturnNullForUnknownSensor() throws IOException {
        reader.close();
        createReader("03:12:00.000,UNKNOWN,30.0,1125");

        DataLog log = reader.readNext().orElseThrow();

        assertNotNull(log.timestamp());
        assertNull(log.sensor());
        assertEquals(30.0, log.value());
        assertEquals(1125, log.control());
    }

    @Test
    void shouldReturnNullForNonNumericValue() throws IOException {
        reader.close();
        createReader("03:12:00.000,PUIS,ABC,1125");

        DataLog log = reader.readNext().orElseThrow();

        assertNotNull(log.timestamp());
        assertEquals(SensorName.PUIS, log.sensor());
        assertNull(log.value());
        assertEquals(1125, log.control());
    }

    @Test
    void shouldReturnNullForNonNumericControl() throws IOException {
        reader.close();
        createReader("03:12:00.000,PUIS,30.0,ABC");

        DataLog log = reader.readNext().orElseThrow();

        assertNotNull(log.timestamp());
        assertEquals(SensorName.PUIS, log.sensor());
        assertEquals(30.0, log.value());
        assertNull(log.control());
    }

}
