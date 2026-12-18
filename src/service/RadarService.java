package service;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import model.DataLog;
import model.RadarConfiguration;
import model.SensorName;
import model.TrackingState;
import reader.DataReader;

public class RadarService {
	
	private DataReader reader;
	private DataAnalyzerService analyzer;
	private RadarConfiguration radarConfiguration;
	
	// Tracking state
	private TrackingState trackingState;
	
	private boolean isTimeSlotOpen;
	private boolean isPowerLow;
	private boolean isObjectLost;
	private boolean hasEchoInTimeSlot;
	private boolean isTransmitterOff;
	private boolean isTransmitterSilent;
	
	// Memorization of results
	private DataLog previousAcceptedEchoInTimeSlot;
	private DataLog previousAcceptedLog;
	private Set<String> acceptedKeys;
	
	// Managing the delays
	private LocalTime firstEchoDeadline;
	private LocalTime nextEchoDeadline;
	private LocalTime powerDeadline;
	
	// Total results
	private int nbLogsRead;
	private int nbLogsAccepted;
	private int nbLogsRejected;
	
	
	
	public RadarService(DataReader reader, DataAnalyzerService analyzer, RadarConfiguration radarConfiguration) {
		//TODO catch IOException for reader
		this.reader = reader;
		this.analyzer = analyzer;
		this.radarConfiguration = radarConfiguration;
	}

	/**
	 * Main script recording the logs of the radar and processing it
	 * @throws IOException
	 */
	public void start() throws IOException {
		System.out.println("Starting analysis");
		
		this.trackingState = TrackingState.ATTENTE;
		
		// Creating the sensors state
		this.isTimeSlotOpen = false;
		this.isPowerLow = false;
		this.isObjectLost = false;
		this.hasEchoInTimeSlot = false;
		this.isTransmitterOff = false;
		this.isTransmitterSilent = false;
		
		this.previousAcceptedEchoInTimeSlot = null;
		this.previousAcceptedLog = null;
		this.acceptedKeys = new HashSet<String>();
		
		// Managing the delays
		this.firstEchoDeadline = null;
		this.nextEchoDeadline = null;
		this.powerDeadline = null;
		
		// Creating the total results
		this.nbLogsRead = 0;
		this.nbLogsAccepted = 0;
		this.nbLogsRejected = 0;
				
		
		while (true) {
			Optional<DataLog> result = this.reader.readNext();

			// Close the script at the end of the file .csv
			if (result.isEmpty()) {
				break;
			}
			
			DataLog dataLog = result.get();
			
			this.nbLogsRead++;
			
			this.processDeadlines(dataLog.timestamp());
			
			
			if (isDataValid(dataLog)) {
				String key = dataLog.timestamp() + "_" + dataLog.sensor().toString();
				this.acceptedKeys.add(key);
				
				this.previousAcceptedLog = dataLog;
				this.nbLogsAccepted++;
				
				this.processDataLog(dataLog);
				
				this.updateTrackingState(dataLog.timestamp());
			} else {
				System.out.println("REJET ligne " + this.nbLogsRead + " : contrôle faux");
				this.nbLogsRejected++;
			}
		}
		
		System.out.println("BILAN lues=" + this.nbLogsRead + " acceptees=" + this.nbLogsAccepted + " rejetees=" + this.nbLogsRejected);
	}

	/**
	 * Control steps to validate a log or rejecting it
	 * @param dataLog
	 * @return
	 */
	private boolean isDataValid(DataLog dataLog) {
		// 4 fields are filled
		if (dataLog == null || dataLog.timestamp() == null || dataLog.sensor() == null || dataLog.value() == null || dataLog.control() == null)
			return false;
		
		// Control field
		if (calculateControlField(dataLog.log()) != dataLog.control())
			return false;
		
		// Not a duplicate
		String key = dataLog.timestamp() + "_" + dataLog.sensor().toString();
		if (this.acceptedKeys.contains(key))
			return false;
		
		// Match the chronology 
		if (this.previousAcceptedLog != null && dataLog.timestamp().isBefore(this.previousAcceptedLog.timestamp()))
			return false;
		
		// Value in the sensor range
		if (!isInSensorRange(dataLog.sensor(), dataLog.value()))
			return false;
			
		// Matching speed of the previous echo
		if (dataLog.sensor().equals(SensorName.DIST) && this.previousAcceptedEchoInTimeSlot != null) {	
			double speed = calculateSpeedBetweenTwoEchoes(dataLog, this.previousAcceptedEchoInTimeSlot);
			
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
	private static int calculateControlField(String log) {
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
		if (sensorName.equals(SensorName.PLAN)) {
			return value == 0 || value == 1;
		} else if (sensorName.equals(SensorName.DIST)) {
			return value >= this.radarConfiguration.sensorDistRangeMin() && value <= this.radarConfiguration.sensorDistRangeMax();
		} else {
			return value >= this.radarConfiguration.sensorPuisRangeMin() && value <= this.radarConfiguration.sensorPuisRangeMax();
		}
	}
	
	/**
	 * If the speed between two echoes is too important, there are two different items
	 * @param newEcho
	 * @param previousEcho
	 * @return
	 */
	// TODO manage data overlapsing between two days
	private static double calculateSpeedBetweenTwoEchoes(DataLog newEcho, DataLog previousEcho) {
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
	
	/**
	 * Process a new data if it is accepted
	 * @param dataLog
	 */
	public void processDataLog(DataLog dataLog) {
		if (dataLog.sensor().equals(SensorName.PLAN)) {
			if (this.isTimeSlotOpen) {
				// Closing the time slot			
				this.isTimeSlotOpen = false;
				this.hasEchoInTimeSlot = false;
				this.isObjectLost = false;
				this.previousAcceptedEchoInTimeSlot = null;
				
				this.firstEchoDeadline = null;
				this.nextEchoDeadline = null;
			} else {
				// Opening the time slot
				this.isTimeSlotOpen = true;
				
				this.firstEchoDeadline = dataLog.timestamp().plusSeconds(this.radarConfiguration.firstEchoDelay());
			}
		} else if (dataLog.sensor().equals(SensorName.DIST)) {
			if (!this.isTimeSlotOpen) {
				System.err.println(dataLog.timestamp() + " ALERTE écho reçu en dehors d'un créneau ouvert");
			} else {
				if (this.isTransmitterOff)
					System.err.println(dataLog.timestamp() + " ALERTE écho reçu alors que l'émetteur est coupé");
				
				this.previousAcceptedEchoInTimeSlot = dataLog;
				this.hasEchoInTimeSlot = true;
				this.isObjectLost = false;
				
				this.firstEchoDeadline = null;
				this.nextEchoDeadline = dataLog.timestamp().plusSeconds(this.radarConfiguration.nextEchoDelay());
			}
		} else {
			this.isTransmitterSilent = false;
			this.powerDeadline = dataLog.timestamp().plusSeconds(this.radarConfiguration.powerDelay());
			
			if (dataLog.value() < 1) {				
				this.isTransmitterOff = true;
				this.isPowerLow = true;
			} else if (dataLog.value() < 20) {
				this.isTransmitterOff = false;
				this.isPowerLow = true;
			} else {
				this.isTransmitterOff = false;
				
				if (dataLog.value() > 24 && this.isPowerLow) {
					this.isPowerLow = false;
				}
			} 
		}
	}
	
	/**
	 * Apply a behavior if one of the 3 delays is expired
	 * @param currentTimestamp
	 */
	private void processDeadlines(LocalTime currentTimestamp) {
		if (this.firstEchoDeadline != null && (this.firstEchoDeadline.isBefore(currentTimestamp) || this.firstEchoDeadline.equals(currentTimestamp))) {
			if (this.isTimeSlotOpen) {
				// No echo detected 20s after the opening of the time slot
				this.isObjectLost = true;	
				this.updateTrackingState(firstEchoDeadline);
			} 
			
			this.firstEchoDeadline = null;
		}
		
		if (this.nextEchoDeadline != null && (this.nextEchoDeadline.isBefore(currentTimestamp) || this.nextEchoDeadline.equals(currentTimestamp))) {
			if (this.isTimeSlotOpen) {
				// No echo detected 6s after the previous one
				this.isObjectLost = true;		
				this.updateTrackingState(nextEchoDeadline);
			}
			
			this.nextEchoDeadline = null;
		}
		
		if (this.powerDeadline != null && (this.powerDeadline.isBefore(currentTimestamp) || this.powerDeadline.equals(currentTimestamp))) {
			// No log from PUIS sensor for 12s
			this.isTransmitterSilent = true;
			this.updateTrackingState(powerDeadline);
			
			this.powerDeadline = null;
		}
	}
	
	
	/**
	 * Keeping the priority between tracking states
	 * @param timestamp
	 */
	private void updateTrackingState(LocalTime timestamp) {
	    TrackingState newState;

	    if (this.isTransmitterSilent || this.isTransmitterOff) {
	        newState = TrackingState.HORS_SERVICE;

	    } else if (this.isObjectLost) {
	        newState = TrackingState.ALARME;

	    } else if (this.isPowerLow) {
	        newState = TrackingState.DEGRADE;

	    } else if (this.isTimeSlotOpen && this.hasEchoInTimeSlot) {
	        newState = TrackingState.POURSUITE;

	    } else if (this.isTimeSlotOpen) {
	        newState = TrackingState.ACQUISITION;

	    } else {
	        newState = TrackingState.ATTENTE;
	    }

	    if (newState != this.trackingState) {
	        System.out.println(timestamp + " ETAT " + this.trackingState + " -> " + newState);
	        this.trackingState = newState;
	    }
	}
}
