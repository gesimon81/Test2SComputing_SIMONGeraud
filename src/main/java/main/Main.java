package main;

import java.io.IOException;

import config.RadarConfigurationLoader;
import model.RadarConfiguration;
import reader.CSVDataReader;
import reader.DataReader;
import service.DataAnalyzerService;
import service.RadarService;

public class Main {
	
	private static final String CONFIG_PATH = "config/radar.properties";
	private static final String DEFAULT_DATA_PATH = "data/donnees_poursuite.csv";

	public static void main(String[] args) throws IOException {		
		String filePath = args.length > 0 ? args[0] : DEFAULT_DATA_PATH;
		
		// try-with-resources to close the buffer in CSVDataReader
		try (DataReader reader = new CSVDataReader(filePath)) {
			RadarConfiguration radarConfiguration = RadarConfigurationLoader.load(CONFIG_PATH);
			DataAnalyzerService analyzer = new DataAnalyzerService(radarConfiguration);
	
			RadarService service = new RadarService(reader, analyzer, radarConfiguration);
			
			service.start();
		} catch (IOException e) {
			System.err.println("Erreur d'entrée/sortie : " + e.getMessage());
		}
	}

}
