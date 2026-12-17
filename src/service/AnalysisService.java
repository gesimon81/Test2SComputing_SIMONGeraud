package service;

import java.io.IOException;
import java.util.Optional;

import model.DataLog;
import reader.DataReader;

public class AnalysisService {

	private DataReader reader;
	private DataAnalyzer analyzer;
	
	public AnalysisService(DataReader reader, DataAnalyzer analyzer) {
		//TODO catch IOException for reader
		this.reader = reader;
		this.analyzer = analyzer;
	}

	public void start() throws IOException {
		System.out.println("Starting analysis");
				
		while (true) {
			Optional<DataLog> result = this.reader.readNext();

			if (result.isEmpty()) {
				break;
			}
			
			DataLog dataLog = result.get();
			
			System.out.println(dataLog.log());
		}
		
		System.out.println("End of analysis");
	}

}
