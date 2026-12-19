package main;

import java.io.IOException;

import config.RadarConfigurationLoader;
import model.RadarConfiguration;
import reader.CSVDataReader;
import reader.DataReader;
import service.RadarService;
import service.DataAnalyzerService;

public class Main {

	public static void main(String[] args) throws IOException {		
		String filePath = args.length > 0 ? args[0] : "data/donnees_poursuite.csv";
		
		// try-with-resources to close the buffer in CSVDataReader
		try (DataReader reader = new CSVDataReader(filePath)) {
			RadarConfiguration radarConfiguration = RadarConfigurationLoader.load("config/radar.properties");
			DataAnalyzerService analyzer = new DataAnalyzerService(radarConfiguration);
	
			RadarService service = new RadarService(reader, analyzer, radarConfiguration);
			
			service.start();
		} catch (IOException e) {
			System.err.println("Erreur d'entrée/sortie : " + e.getMessage());
		}
	}

}
