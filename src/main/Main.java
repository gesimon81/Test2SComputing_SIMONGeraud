package main;

import java.io.IOException;

import reader.CSVDataReader;
import reader.DataReader;
import service.RadarService;
import service.DataAnalyzerService;

public class Main {

	public static void main(String[] args) throws IOException {
		DataReader reader = new CSVDataReader("data/donnees_poursuite.csv");
		DataAnalyzerService analyzer = new DataAnalyzerService();

		RadarService service = new RadarService(reader, analyzer);
		
		service.start();
	}

}
