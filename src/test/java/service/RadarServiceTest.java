package service;


import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import config.RadarConfigurationLoader;
import model.DataLog;
import model.RadarConfiguration;
import model.SensorName;
import reader.DataReader;

public class RadarServiceTest {

    private RadarConfiguration radarConfiguration;
    private DataAnalyzerService analyzerService;

    private PrintStream originalOut;
    private PrintStream originalErr;

    private ByteArrayOutputStream output;
    private ByteArrayOutputStream error;

    @BeforeEach
    void setUp() throws Exception {
        this.radarConfiguration = RadarConfigurationLoader.load("config/radar.test.properties");

        this.analyzerService = new DataAnalyzerService(this.radarConfiguration);

        // Using the results send as display in the service
        this.originalOut = System.out;
        this.originalErr = System.err;

        this.output = new ByteArrayOutputStream();
        this.error = new ByteArrayOutputStream();

        System.setOut(new PrintStream(this.output, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(this.error, true, StandardCharsets.UTF_8));
    }

    @AfterEach
    void tearDown() {
        System.setOut(this.originalOut);
        System.setErr(this.originalErr);

        this.radarConfiguration = null;
        this.analyzerService = null;
    }

    /*
     * Helpers
     */

    /**
     * Creates a DataLog with a valid control field.
     * The control is the sum of the character codes of the first three CSV fields, without the commas.
     */
    private DataLog createDataLog(String timestamp, SensorName sensor, double value) {
        String rawData = timestamp + "," + sensor + "," + String.format(Locale.ROOT, "%.1f", value);

        int control = rawData.replace(",", "").chars().sum();

        String rawLog = rawData + "," + control;

        return new DataLog(LocalTime.parse(timestamp), sensor, value, control, rawLog);
    }

    /**
     * Creates a DataLog with an incorrect control field.
     */
    private DataLog createInvalidDataLog(String timestamp, SensorName sensor, double value) {
        DataLog validLog = createDataLog(timestamp, sensor, value);

        return new DataLog(validLog.timestamp(), validLog.sensor(), validLog.value(), validLog.control() + 1, validLog.log().substring(0, validLog.log().lastIndexOf(',') + 1) + (validLog.control() + 1));
    }

    /**
     * Runs RadarService with an in-memory reader and returns the standard output and error output.
     */
    private ConsoleOutput runService(DataLog... logs) throws IOException {
        DataReader reader = new InMemoryDataReader(List.of(logs));

        RadarService radarService = new RadarService(reader, this.analyzerService, this.radarConfiguration);

        radarService.start();

        return new ConsoleOutput(this.output.toString(StandardCharsets.UTF_8), this.error.toString(StandardCharsets.UTF_8));
    }

    /**
     * Helper to test the change of state
     */
    private void assertStateTransition(ConsoleOutput result, String timestamp, String oldState, String newState) {
        String expected = timestamp + " ETAT " + oldState + " -> " + newState;

        assertTrue(result.stdout().contains(expected), "Transition absente : " + expected + "\nSortie obtenue :\n" + result.stdout());
    }

    /**
     * Helper to verify the results of type ALERTE
     */
    private void assertAlert(ConsoleOutput result, String timestamp, String message) {
        String expected = timestamp + " ALERTE";

        assertTrue(result.stderr().contains(expected), "Alerte absente : " + expected + "\nErreurs obtenues :\n" + result.stderr());

        assertTrue(result.stderr().contains(message), "Message d'alerte absent : " + message);
    }

    private record ConsoleOutput(String stdout, String stderr) {}

    /**
     * In-memory implementation of DataReader.
     */
    private static class InMemoryDataReader implements DataReader {
        private final List<DataLog> logs;
        private int index = 0;

        private InMemoryDataReader(List<DataLog> logs) {
            this.logs = new ArrayList<>(logs);
        }

        @Override
        public Optional<DataLog> readNext() {
            if (this.index >= this.logs.size()) {
                return Optional.empty();
            }

            return Optional.of(this.logs.get(this.index++));
        }

        @Override
        public void close() throws IOException {
            // Nothing to close for an in-memory reader.
        }
    }

    
    /*
     * Initial state and basic transitions
     */

    @Test
    void shouldStartInWaitingState() throws IOException {
        ConsoleOutput result = runService();

        assertFalse(result.stdout().contains(" ETAT "));
        assertTrue(result.stdout().contains("BILAN lues=0 acceptees=0 rejetees=0"));
    }

    @Test
    void shouldOpenTimeSlotAndStartAcquisition() throws IOException {
        ConsoleOutput result = runService(createDataLog("03:12:00.000", SensorName.PLAN, 1.0));

        assertStateTransition(result, "03:12:00.000", "ATTENTE", "ACQUISITION");
    }

    @Test
    void shouldStartTrackingAfterFirstEcho() throws IOException {
        ConsoleOutput result = runService(
                createDataLog("03:12:00.000", SensorName.PLAN, 1.0),
                createDataLog("03:12:14.500", SensorName.DIST, 200.0)
        );

        assertStateTransition(result, "03:12:00.000", "ATTENTE", "ACQUISITION");

        assertStateTransition(result, "03:12:14.500", "ACQUISITION", "POURSUITE");

        assertFalse(result.stdout().contains("ALARME"));
    }

    @Test
    void shouldReturnToWaitingWhenTimeSlotCloses() throws IOException {
        ConsoleOutput result = runService(
                createDataLog("03:12:00.000", SensorName.PLAN, 1.0),
                createDataLog("03:12:02.000", SensorName.DIST, 200.0),
                createDataLog("03:12:03.000", SensorName.PLAN, 0.0)
        );

        assertStateTransition(result, "03:12:00.000", "ATTENTE", "ACQUISITION");

        assertStateTransition(result, "03:12:02.000", "ACQUISITION", "POURSUITE");

        assertStateTransition(result, "03:12:03.000","POURSUITE","ATTENTE");
    }

    /*
     * Object lost and deadlines
     */

    @Test
    void shouldDeclareObjectLostTwentySecondsAfterOpeningSlot() throws IOException {
        ConsoleOutput result = runService(
                createDataLog("03:20:00.000", SensorName.PLAN, 1.0),
                createDataLog("03:20:23.100", SensorName.PUIS, 30.0)
        );

        assertStateTransition(result, "03:20:00.000", "ATTENTE", "ACQUISITION");

        assertStateTransition(result, "03:20:20.000", "ACQUISITION", "ALARME");

        // The PUIS log is processed after the expired deadline.
        assertTrue(result.stdout().contains("BILAN lues=2 acceptees=2 rejetees=0"));
    }

    @Test
    void shouldDeclareObjectLostSixSecondsAfterLastEcho() throws IOException {
        ConsoleOutput result = runService(
                createDataLog("03:20:00.000", SensorName.PLAN, 1.0),
                createDataLog("03:20:02.000", SensorName.DIST, 200.0),
                createDataLog("03:20:09.000", SensorName.PUIS, 30.0)
        );

        assertStateTransition(result, "03:20:00.000", "ATTENTE","ACQUISITION");

        assertStateTransition(result, "03:20:02.000", "ACQUISITION", "POURSUITE");

        assertStateTransition(result, "03:20:08.000", "POURSUITE","ALARME");
    }

    @Test
    void shouldRecoverTrackingWhenNewEchoIsAccepted() throws IOException {
        ConsoleOutput result = runService(
                createDataLog("03:20:00.000", SensorName.PLAN, 1.0),
                createDataLog("03:20:02.000", SensorName.DIST, 200.0),
                createDataLog("03:20:09.000", SensorName.PUIS, 30.0),
                createDataLog("03:20:10.000", SensorName.DIST, 220.0)
        );

        assertStateTransition(result, "03:20:08.000", "POURSUITE", "ALARME");

        assertStateTransition(result, "03:20:10.000", "ALARME", "POURSUITE");
    }

    @Test
    void shouldNotDeclareObjectLostWhenFirstEchoArrivesBeforeDeadline() throws IOException {
        ConsoleOutput result = runService(
                createDataLog("03:20:00.000", SensorName.PLAN, 1.0),
                createDataLog("03:20:19.999", SensorName.DIST, 200.0)
        );

        assertStateTransition(result, "03:20:19.999", "ACQUISITION", "POURSUITE");

        assertFalse(result.stdout().contains("ALARME"));
    }

    @Test
    void shouldNotProcessDeadlinesAfterEndOfFile() throws IOException {
        ConsoleOutput result = runService(
                createDataLog("03:20:00.000", SensorName.PLAN, 1.0)
        );

        assertStateTransition(result, "03:20:00.000", "ATTENTE", "ACQUISITION");

        // The first echo deadline has not been revealed by a later log.
        assertFalse(result.stdout().contains("ALARME"));
    }

    /*
     * Power management and state priority
     */

    @Test
    void shouldApplyPowerLowHysteresis() throws IOException {
        ConsoleOutput result = runService(
                createDataLog("03:30:00.000", SensorName.PUIS, 19.5),
                createDataLog("03:30:01.000", SensorName.PUIS, 22.0),
                createDataLog("03:30:02.000", SensorName.PUIS, 24.3)
        );

        assertStateTransition(result, "03:30:00.000", "ATTENTE", "DEGRADE");

        assertStateTransition(result, "03:30:02.000", "DEGRADE","ATTENTE");

        // At 22 kW, the low-power state must remain active.
        assertFalse(result.stdout().contains("03:30:01.000 ETAT"));
    }

    @Test
    void shouldSwitchToOutOfServiceWhenTransmitterIsCutOff() throws IOException {
        ConsoleOutput result = runService(
                createDataLog("03:30:00.000", SensorName.PUIS, 0.5)
        );

        assertStateTransition(result, "03:30:00.000", "ATTENTE", "HORS_SERVICE");
    }

    @Test
    void shouldSwitchToOutOfServiceWhenTransmitterIsSilent() throws IOException {
        ConsoleOutput result = runService(
                createDataLog("03:30:00.000", SensorName.PUIS, 30.0),
                createDataLog("03:30:13.000", SensorName.PLAN, 1.0)
        );

        assertStateTransition(result, "03:30:12.000", "ATTENTE", "HORS_SERVICE");
    }

    @Test
    void shouldKeepOutOfServiceStateAboveOtherStates() throws IOException {
        ConsoleOutput result = runService(
                createDataLog("03:30:00.000", SensorName.PUIS, 0.5),
                createDataLog("03:30:01.000", SensorName.PLAN, 1.0),
                createDataLog("03:30:02.000", SensorName.DIST, 200.0)
        );

        assertStateTransition(result, "03:30:00.000", "ATTENTE", "HORS_SERVICE");

        // The time slot opens, but HORS_SERVICE remains the priority state.
        assertFalse(result.stdout().contains("03:30:01.000 ETAT"));

        // The echo is processed despite the transmitter being cut off.
        assertFalse(result.stdout().contains("03:30:02.000 ETAT"));
    }

    /*
     * Alerts
     */

    @Test
    void shouldRaiseAlertForEchoOutsideTimeSlot() throws IOException {
        ConsoleOutput result = runService(createDataLog("03:40:00.000", SensorName.DIST, 200.0));

        assertAlert(result, "03:40:00.000", "écho reçu en dehors d'un créneau ouvert");

        // An echo outside a slot has no effect on the tracking state.
        assertFalse(result.stdout().contains(" ETAT "));
    }

    @Test
    void shouldRaiseAlertForEchoWhileTransmitterIsCutOff() throws IOException {
        ConsoleOutput result = runService(
                createDataLog("03:40:00.000", SensorName.PUIS, 0.5),
                createDataLog("03:40:01.000", SensorName.PLAN, 1.0),
                createDataLog("03:40:02.000", SensorName.DIST, 200.0)
        );

        assertAlert(result,"03:40:02.000", "écho reçu alors que l'émetteur est coupé");
    }

    /*
     * Rejected logs and counters
     */

    @Test
    void shouldRejectInvalidLogAndCountIt() throws IOException {
        ConsoleOutput result = runService(
                createDataLog("03:50:00.000", SensorName.PUIS, 30.0),
                createInvalidDataLog("03:50:01.000", SensorName.PUIS, 30.0),
                createDataLog("03:50:02.000", SensorName.PUIS, 30.0)
        );

        assertTrue(result.stdout().contains("REJET ligne 2"));

        assertTrue(result.stdout().contains("BILAN lues=3 acceptees=2 rejetees=1"));
    }

    @Test
    void shouldNotAdvanceDeadlinesWhenLogIsRejected() throws IOException {
        ConsoleOutput result = runService(
                createDataLog("03:20:00.000", SensorName.PLAN, 1.0),
                createInvalidDataLog("03:20:30.000", SensorName.PUIS, 30.0),
                createDataLog("03:20:31.000", SensorName.PUIS, 30.0)
        );

        // The deadline expires at 03:20:20, not at the rejected log's time.
        assertStateTransition(result, "03:20:20.000", "ACQUISITION", "ALARME");

        assertTrue(result.stdout().contains("BILAN lues=3 acceptees=2 rejetees=1"));
    }
}
