package service;

import java.io.IOException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import model.DataLog;
import model.DataValidationError;
import model.DeadlineType;
import model.ExpiredDeadline;
import model.RadarConfiguration;
import model.TrackingState;
import reader.DataReader;

public class RadarService {
	
	private final DataReader reader;
	private final DataAnalyzerService analyzer;
	private final RadarConfiguration radarConfiguration;
	
	private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
	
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
		// The IOException from reader is let throwable as it should avoid the script if we can't access the datasource
		this.reader = reader;
		this.analyzer = analyzer;
		this.radarConfiguration = radarConfiguration;
	}

	/**
	 * Main script recording the logs of the radar and processing it
	 * @throws IOException
	 */
	public void start() throws IOException {
		System.out.println("Début de l'analyse");
		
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
			
			DataValidationError dataValidation = this.analyzer.checkDataValidation(dataLog, this.lastAcceptedLog, this.previousAcceptedEchoInTimeSlot, this.acceptedKeys);
			switch (dataValidation) {
				case NO_ERROR:
					// A rejected log doesn't move time forward
					this.processDeadlines(dataLog.timestamp());
					
					
					String key = dataLog.timestamp() + "_" + dataLog.sensor().toString();
					this.acceptedKeys.add(key);
					
					this.lastAcceptedLog = dataLog;
					this.nbLogsAccepted++;
					
					this.processDataLog(dataLog);
					
					this.updateTrackingState(dataLog.timestamp());
					
					break;
					
				case INCORRECT_FIELD:
					System.out.println("REJET ligne " + this.nbLogsRead + " : contrôle faux - champ non lisible");
					this.nbLogsRejected++;
					break;
					
				case NUMBER_OF_FIELDS:
					System.out.println("REJET ligne " + this.nbLogsRead + " : contrôle faux - nombre de champs incorrect");
					this.nbLogsRejected++;
					break;
					
				case CONTROL_VALUE:
					System.out.println("REJET ligne " + this.nbLogsRead + " : contrôle faux - champ de contrôle incorrect");
					this.nbLogsRejected++;
					break;
					
				case DUPLICATED:
					System.out.println("REJET ligne " + this.nbLogsRead + " : contrôle faux - relevé en doublon");
					this.nbLogsRejected++;
					break;
				
				case TIMELINE_ERROR:
					System.out.println("REJET ligne " + this.nbLogsRead + " : contrôle faux - horodatage antérieur au dernier relevé");
					this.nbLogsRejected++;
					break;
					
				case OUT_OF_RANGE:
					System.out.println("REJET ligne " + this.nbLogsRead + " : contrôle faux - valeur hors de la plage du capteur");
					this.nbLogsRejected++;
					break;
					
				case ECHO_SPEED:
					System.out.println("REJET ligne " + this.nbLogsRead + " : contrôle faux - vitesse apparente trop importante");
					this.nbLogsRejected++;
					break;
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
					System.err.println(dataLog.timestamp().format(TIME_FORMATTER) + " ALERTE écho reçu en dehors d'un créneau ouvert");
				} else {
					if (this.isTransmitterOff)
						System.err.println(dataLog.timestamp().format(TIME_FORMATTER) + " ALERTE écho reçu alors que l'émetteur est coupé");
					
					this.previousAcceptedEchoInTimeSlot = dataLog;
					this.hasEchoInTimeSlot = true;
					this.isObjectLost = false;
					
					this.firstEchoDeadline = null;
					this.nextEchoDeadline = dataLog.timestamp().plusSeconds(this.radarConfiguration.nextEchoDelay());
				}
				
				break;
			case PLAN:
				if (this.isTimeSlotOpen && dataLog.value() == 0) {
					// Closing the time slot			
					this.isTimeSlotOpen = false;
					this.hasEchoInTimeSlot = false;
					this.isObjectLost = false;
					this.previousAcceptedEchoInTimeSlot = null;
					
					this.firstEchoDeadline = null;
					this.nextEchoDeadline = null;
				} else if (!this.isTimeSlotOpen && dataLog.value() == 1){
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
					
					if (dataLog.value() >= 24 && this.isPowerLow) {
						this.isPowerLow = false;
					}
				} 
				
				break;
			default:
				break;
		
		}
	}
	
	/**
	 * Apply a behavior if one of the 3 delays is expired.
	 * The use of a List will allow to avoid conflict in chronology when applying the deadlines
	 * @param currentTimestamp
	 */
	private void processDeadlines(LocalTime currentTimestamp) {
		List<ExpiredDeadline> expiredDeadlines = new ArrayList<>();
		
		// Collecting the expired deadlines
		
		// !LocalTime.isAfter() is equivalent to .isBefore() + equals()
		if (this.firstEchoDeadline != null && !this.firstEchoDeadline.isAfter(currentTimestamp)) {
			if (this.isTimeSlotOpen) {
				// No echo detected 20s after the opening of the time slot
				expiredDeadlines.add(new ExpiredDeadline(firstEchoDeadline, DeadlineType.FIRST_ECHO));
			} 
			
			this.firstEchoDeadline = null;
		}
		
		if (this.nextEchoDeadline != null && !this.nextEchoDeadline.isAfter(currentTimestamp)) {
			if (this.isTimeSlotOpen) {
				// No echo detected 6s after the previous one
				expiredDeadlines.add(new ExpiredDeadline(nextEchoDeadline, DeadlineType.NEXT_ECHO));
			}
			
			this.nextEchoDeadline = null;
		}
		
		if (this.powerDeadline != null && !this.powerDeadline.isAfter(currentTimestamp)) {
			// No log from PUIS sensor for 12s
			expiredDeadlines.add(new ExpiredDeadline(powerDeadline, DeadlineType.POWER));
			
			this.powerDeadline = null;
		}
		
		// Sorting from oldest to newest
		expiredDeadlines.sort(Comparator.comparing(ExpiredDeadline::timestamp));
		
		// Applying events
		for (ExpiredDeadline deadline : expiredDeadlines) {
			this.applyExpiredDeadline(deadline);
		}
	}
	
	/**
	 * Apply the state conditions changes at each deadline's expiration trigger, not when we detect several deadlines triggered
	 * @param deadline
	 */
	private void applyExpiredDeadline(ExpiredDeadline deadline) {
	    switch (deadline.type()) {
	        case FIRST_ECHO, NEXT_ECHO -> {
	            // No echo detected within the expected delay
	            this.isObjectLost = true;
	        }

	        case POWER -> {
	            // No log from PUIS sensor for 12s
	            this.isTransmitterSilent = true;
	        }
	    }

	    this.updateTrackingState(deadline.timestamp());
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
	        System.out.println(timestamp.format(TIME_FORMATTER) + " ETAT " + this.trackingState + " -> " + newState);
	        this.trackingState = newState;
	    }
	}
}
