package tests;

import org.junit.platform.suite.api.SelectClasses;
import org.junit.platform.suite.api.Suite;

@Suite
@SelectClasses({ CSVDataReaderTest.class, DataAnalyzerServiceTest.class })
public class TestsSuiteDataAcquisition {

}
