package reader;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;

import model.DataLog;
import model.SensorName;

public class CSVDataReader implements DataReader {
	
	private final BufferedReader reader;
	
	private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
	
	public CSVDataReader(String filePath) throws IOException {
		this.reader = Files.newBufferedReader(Path.of(filePath));
		
		// Skip CSV header
		String header = this.reader.readLine();
		
		if (header == null)
			throw new IOException("CSV file is empty");
	}
	
	/**
	 * Optional will be used in the service to notify the end of the file
	 */
	@Override
	public Optional<DataLog> readNext() throws IOException {
		String line = reader.readLine();
		
		if (line == null) {
			return Optional.empty();
		} 
		
		return Optional.of(parseLine(line));
	}

	/**
	 * The reader doesn't analyze the data. So for missing data, the element is still returned and will be controlled on the service
	 * @param line
	 * @return
	 */
	private DataLog parseLine(String line) {
		String[] fields = line.split(",", -1);
		
		// Parsing fields into DataLog object
		return new DataLog(
				fields.length > 0 ? parseHelperTimestamp(fields[0]) : null,
				fields.length > 1 ? parseHelperSensorName(fields[1]) : null,
				fields.length > 2 ? parseHelperValue(fields[2]) : null,
				fields.length > 3 ? parseHelperControl(fields[3]) : null,
				line
		);
	}
	
	private static LocalTime parseHelperTimestamp(String field) {
		if (field == null || field.isBlank())
			return null;
		
		try {
			return LocalTime.parse(field, TIME_FORMATTER);
		} catch (DateTimeParseException e) {
			return null;
		}
	}
	
	private static SensorName parseHelperSensorName(String field) {
		if (field == null || field.isBlank())
			return null;
		
		try {
			return SensorName.valueOf(field);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
	
	private static Double parseHelperValue(String field) {
		if (field == null || field.isBlank())
			return null;
		
		try {
			return Double.parseDouble(field);
		} catch (NumberFormatException e) {
			return null;
		}
	}
	
	private static Integer parseHelperControl(String field) {
		if (field == null || field.isBlank())
			return null;
		
		try {
			return Integer.parseInt(field);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	@Override
	public void close() throws IOException {
		this.reader.close();
	}
}
