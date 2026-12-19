package service;


import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import config.RadarConfigurationLoader;
import model.DataLog;
import model.DataValidationError;
import model.RadarConfiguration;
import model.SensorName;

public class DataAnalyzerServiceTest {
	
	private DataAnalyzerService analyzerService;
	private RadarConfiguration radarConfiguration;
	
	// Default state
	private DataLog lastAcceptedLog;
	private DataLog previousAcceptedEchoInTimeSlot;
	private Set<String> acceptedKeys;
		
	private static final String VALID_LOG = "22:06:00.214,PUIS,30.0,1125";

	@BeforeEach
	void setUp() throws Exception {
		this.radarConfiguration = RadarConfigurationLoader.load("config/radar.test.properties");
		this.analyzerService = new DataAnalyzerService(this.radarConfiguration);
		
		// Reset analyzer context
		this.lastAcceptedLog = null;
		this.previousAcceptedEchoInTimeSlot = null;
		this.acceptedKeys = new HashSet<>();
	}

	@AfterEach
	void tearDown() throws Exception {
		this.radarConfiguration = null;
		this.analyzerService = null;
		
		this.lastAcceptedLog = null;
		this.previousAcceptedEchoInTimeSlot = null;
		this.acceptedKeys = null;
	}

	/**
     * Creates a DataLog from its four CSV attributes.
     */
    private DataLog createDataLog(String timestamp, SensorName sensor, Double value, Integer control) {
        String rawLog = timestamp + "," + sensor + "," + value + "," + control;

        return new DataLog(LocalTime.parse(timestamp), sensor, value, control, rawLog);
    }
    
    private DataLog createDataLog(
            LocalTime timestamp,
            SensorName sensor,
            Double value,
            Integer control,
            String rawLog) {

        return new DataLog(
                timestamp,
                sensor,
                value,
                control,
                rawLog
        );
    }
    
    /**
     * Validates a log using the default test context.
     */
    private boolean isValid(DataLog dataLog) {
        return this.analyzerService.checkDataValidation(dataLog, this.lastAcceptedLog, this.previousAcceptedEchoInTimeSlot, this.acceptedKeys).equals(DataValidationError.NO_ERROR);
    }
	
    @Test
    void shouldValidateAllConditions() {
    	DataLog dataLog = createDataLog("22:06:00.214", SensorName.PUIS, 30.0, 1125);
    	
        assertTrue(isValid(dataLog));
    }
    
    // Condition 1 : 4 fields
    // Parsing and throwing exceptions are tested on CSVDataReaderTest.java . Those tests are for controlling what happens with null values that can be created when parsing
    @Test
    void shouldRejectMissingTimestamp() {
        DataLog dataLog = createDataLog(null, SensorName.PUIS, 30.0, 1125, "22:06:00.214,PUIS,30.0,1125");

        assertFalse(isValid(dataLog));
    }

    @Test
    void shouldRejectMissingSensor() {
        DataLog dataLog = createDataLog(LocalTime.parse("22:06:00.214"), null, 30.0, 1125, "22:06:00.214,,30.0,1125");

        assertFalse(isValid(dataLog));
    }

    @Test
    void shouldRejectMissingValue() {
        DataLog dataLog = createDataLog(LocalTime.parse("22:06:00.214"), SensorName.PUIS, null, 1125, "22:06:00.214,PUIS,,1125");

        assertFalse(isValid(dataLog));
    }

    @Test
    void shouldRejectMissingControl() {
        DataLog dataLog = createDataLog(LocalTime.parse("22:06:00.214"), SensorName.PUIS, 30.0, null, "22:06:00.214,PUIS,30.0,");

        assertFalse(isValid(dataLog));
    }
    
    @Test
    void shouldRejectNullDataLog() {
        assertFalse(isValid(null));
    }
    
    @Test
    void shouldRejectMoreThanFourFields() {
        DataLog dataLog = createDataLog("22:06:00.214", SensorName.PUIS, 30.0, 1125);
        
        assertTrue(isValid(dataLog));

        DataLog malformedLog = new DataLog(dataLog.timestamp(), dataLog.sensor(), dataLog.value(), dataLog.control(), dataLog.log() + ",EXTRA");

        assertFalse(isValid(malformedLog));
    }
    
    // Condition 2 : Control Field
    @Test
    void shouldRejectIncorrectControlField() {
    	DataLog dataLog = createDataLog("22:06:00.214", SensorName.PUIS, 30.0, 1130);

        assertFalse(isValid(dataLog));
    }

    // Condition 3 : Duplicate log
    @Test
    void shouldRejectDuplicate() {
    	DataLog previousDataLog = createDataLog("22:06:00.214", SensorName.PUIS, 30.0, 1125);
    	DataLog dataLog = createDataLog("22:06:00.214", SensorName.PUIS, 38.0, 1133);
    	
    	assertTrue(isValid(previousDataLog));
    	assertTrue(isValid(dataLog));
    	
    	String previousKey = previousDataLog.timestamp() + "_" + previousDataLog.sensor().toString();
    	this.acceptedKeys.add(previousKey);
    	
    	assertFalse(isValid(dataLog));
    }
    
    // Condition 4 : Timeline
    @Test
    void shouldRejectTimelineIncoherence() {
    	DataLog previousDataLog = createDataLog("22:07:17.707", SensorName.DIST, 1185.7, 1243);
    	DataLog dataLog = createDataLog("22:06:00.214", SensorName.PUIS, 30.0, 1125);
    	
    	assertTrue(isValid(previousDataLog));
    	assertTrue(isValid(dataLog));
    	
    	this.lastAcceptedLog = previousDataLog;
    	
    	assertFalse(isValid(dataLog));
    }
    
    // Condition 5: Value in sensor's range
    @Test
    void shouldRejectValueOutOfRange() {
    	DataLog dataLogPUISLesser = createDataLog("22:06:00.214", SensorName.PUIS, -20.0, 1169);
    	DataLog dataLogPUISHigher = createDataLog("22:06:00.214", SensorName.PUIS, 100.0, 1163);
    	DataLog dataLogPLAN = createDataLog("22:06:00.214", SensorName.PLAN, 5.0, 1057);
    	DataLog dataLogDISTLesser = createDataLog("22:06:00.214", SensorName.DIST, 50.0, 1114);
    	DataLog dataLogDISTHigher = createDataLog("22:06:00.214", SensorName.DIST, 8000.0, 1213);

    	assertFalse(isValid(dataLogPUISLesser));
    	assertFalse(isValid(dataLogPUISHigher));
    	assertFalse(isValid(dataLogPLAN));
    	assertFalse(isValid(dataLogDISTLesser));
    	assertFalse(isValid(dataLogDISTHigher));
    }
    
    // Condition 6: Speed between two echoes
    @Test
    void shouldRejectValueTooFastBetweenTwoEchoes() {
    	DataLog previousDataLog = createDataLog("22:09:03.159", SensorName.DIST, 876.1, 1193);
    	DataLog dataLog = createDataLog("22:09:11.548", SensorName.DIST, 1840.0, 1233); 
    	
    	assertTrue(isValid(previousDataLog));
    	assertTrue(isValid(dataLog));
    	
    	this.previousAcceptedEchoInTimeSlot = previousDataLog;
    	
    	assertFalse(isValid(dataLog));
    }
}
