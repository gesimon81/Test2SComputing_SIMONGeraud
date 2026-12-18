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
	
	private final DataReader reader;
	private final DataAnalyzerService analyzer;
	private final RadarConfiguration radarConfiguration;
	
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
	private DataLog lastAcceptedLog;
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
		this.lastAcceptedLog = null;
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
			
			
			if (this.analyzer.isDataValid(dataLog, this.lastAcceptedLog, this.previousAcceptedEchoInTimeSlot, this.acceptedKeys)) {
				String key = dataLog.timestamp() + "_" + dataLog.sensor().toString();
				this.acceptedKeys.add(key);
				
				this.lastAcceptedLog = dataLog;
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
	 * Process a new data if it is accepted
	 * @param dataLog
	 */
	private void processDataLog(DataLog dataLog) {
		switch (dataLog.sensor()) {
			case DIST:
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
				
				break;
			case PLAN:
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
				
				break;
			case PUIS:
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
				
				break;
			default:
				break;
		
		}
	}
	
	
	private void processDataLog2(DataLog dataLog) {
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
