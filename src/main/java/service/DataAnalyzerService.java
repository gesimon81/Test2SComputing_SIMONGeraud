package service;

import java.time.Duration;
import java.util.Set;

import model.DataLog;
import model.DataValidationError;
import model.RadarConfiguration;
import model.SensorName;

public class DataAnalyzerService {
	
	private final RadarConfiguration radarConfiguration;
	
	public DataAnalyzerService(RadarConfiguration radarConfiguration) {
		this.radarConfiguration = radarConfiguration;
	}
	
	/**
	 * Control steps to validate a log or rejecting it
	 * @param dataLog
	 * @param lastAcceptedLog
	 * @param previousAcceptedEchoInTimeSlot
	 * @param acceptedKeys
	 * @return
	 */
	public DataValidationError checkDataValidation(DataLog dataLog, DataLog lastAcceptedLog, DataLog previousAcceptedEchoInTimeSlot, Set<String> acceptedKeys) {
		// 4 fields are filled
		if (dataLog == null || dataLog.timestamp() == null || dataLog.sensor() == null || dataLog.value() == null || dataLog.control() == null)
			return DataValidationError.INCORRECT_FIELD;
		
		String [] fields = dataLog.log().split(",", -1);
		if (fields.length != 4)
			return DataValidationError.NUMBER_OF_FIELDS;
		
		// Control field
		if (this.calculateControlField(dataLog.log()) != dataLog.control())
			return DataValidationError.CONTROL_VALUE;
		
		// Not a duplicate
		String key = dataLog.timestamp() + "_" + dataLog.sensor().toString();
		if (acceptedKeys.contains(key))
			return DataValidationError.DUPLICATED;
		
		// Match the chronology 
		if (lastAcceptedLog != null && dataLog.timestamp().isBefore(lastAcceptedLog.timestamp()))
			return DataValidationError.TIMELINE_ERROR;
		
		// Value in the sensor range
		if (!isInSensorRange(dataLog.sensor(), dataLog.value()))
			return DataValidationError.OUT_OF_RANGE;
			
		// Matching speed of the previous echo
		if (dataLog.sensor().equals(SensorName.DIST) && previousAcceptedEchoInTimeSlot != null) {	
			double speed = this.calculateSpeedBetweenTwoEchoes(dataLog, previousAcceptedEchoInTimeSlot);
			
			if (speed < 0 || speed > this.radarConfiguration.maxEchoSpeed()) {
				return DataValidationError.ECHO_SPEED;
			}
		}	
	
		return DataValidationError.NO_ERROR;
	}
	
	public boolean isDataValid2(DataLog dataLog, DataLog lastAcceptedLog, DataLog previousAcceptedEchoInTimeSlot, Set<String> acceptedKeys) {
		// 4 fields are filled
		if (dataLog == null || dataLog.timestamp() == null || dataLog.sensor() == null || dataLog.value() == null || dataLog.control() == null)
			return false;
		
		String [] fields = dataLog.log().split(",", -1);
		if (fields.length != 4)
			return false;
		
		// Control field
		if (this.calculateControlField(dataLog.log()) != dataLog.control())
			return false;
		
		// Not a duplicate
		String key = dataLog.timestamp() + "_" + dataLog.sensor().toString();
		if (acceptedKeys.contains(key))
			return false;
		
		// Match the chronology 
		if (lastAcceptedLog != null && dataLog.timestamp().isBefore(lastAcceptedLog.timestamp()))
			return false;
		
		// Value in the sensor range
		if (!isInSensorRange(dataLog.sensor(), dataLog.value()))
			return false;
			
		// Matching speed of the previous echo
		if (dataLog.sensor().equals(SensorName.DIST) && previousAcceptedEchoInTimeSlot != null) {	
			double speed = this.calculateSpeedBetweenTwoEchoes(dataLog, previousAcceptedEchoInTimeSlot);
			
			if (speed < 0 || speed > this.radarConfiguration.maxEchoSpeed()) {
				return false;
			}
		}	
	
		return true;
	}

	/***
	 * Control value must be equals to sum of the code of characters from timestamp, sensor, value without the commas
	 * @param log
	 * @return
	 */
	private int calculateControlField(String log) {
		// Previous control made sure we have 4 fields
		String[] fields = log.split(",", -1);
		String logSubstring = (fields[0] + fields[1] + fields[2]).replace(",", "");		
		
		// Calculating the ASCII code sum
		int sum = 0;
		
		for (int i = 0; i < logSubstring.length(); i++) {
			// Casting a char variable as an int will return the ASCII code
			int charAscii = (int) logSubstring.charAt(i);
			sum += charAscii;
		}
		
		return sum;
	}
	
	/**
	 * Log value must be in the sensor range
	 * @param sensorName
	 * @param value
	 * @return
	 */
	private boolean isInSensorRange(SensorName sensorName, Double value) {
		// If SensorName enum is expanded, the switch will notify the missing cases 
		return switch (sensorName) {
			case PLAN -> value == 0 || value == 1;
			
			case DIST -> value >= this.radarConfiguration.sensorDistRangeMin() && value <= this.radarConfiguration.sensorDistRangeMax();
			
			case PUIS -> value >= this.radarConfiguration.sensorPuisRangeMin() && value <= this.radarConfiguration.sensorPuisRangeMax();
		};
	}
	
	/**
	 * If the speed between two echoes is too important, there are two different items
	 * @param newEcho
	 * @param previousEcho
	 * @return
	 */
	// TODO manage data overlapsing between two days
	private double calculateSpeedBetweenTwoEchoes(DataLog newEcho, DataLog previousEcho) {
		Duration duration = Duration.between(previousEcho.timestamp(), newEcho.timestamp());
		
		// toNanos() to keep the precision to ms
		double elapsedSeconds = duration.toNanos() / 1_000_000_000.0;
		
		// Avoid dividing by 0
		if (elapsedSeconds <= 0) {
			return -1;
		}
		
		double distanceDifference = Math.abs(newEcho.value() - previousEcho.value());
	
		double speed = distanceDifference / elapsedSeconds;
		
		return speed;
	}
}
