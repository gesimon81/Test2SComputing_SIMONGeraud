package main;


import org.junit.platform.suite.api.SelectClasses;
import org.junit.platform.suite.api.Suite;

import reader.CSVDataReaderTest;
import service.DataAnalyzerServiceTest;
import service.RadarServiceTest;

@Suite
@SelectClasses({ CSVDataReaderTest.class, DataAnalyzerServiceTest.class, RadarServiceTest.class })
public class TestAll {

}
