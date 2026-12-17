package main;

import java.io.IOException;

import reader.CSVDataReader;
import reader.DataReader;
import service.AnalysisService;
import service.DataAnalyzer;

public class Main {

	public static void main(String[] args) throws IOException {
		DataReader reader = new CSVDataReader("data/donnees_poursuite.csv");
		DataAnalyzer analyzer = new DataAnalyzer();

		AnalysisService service = new AnalysisService(reader, analyzer);
		
		service.start();
	}

}
