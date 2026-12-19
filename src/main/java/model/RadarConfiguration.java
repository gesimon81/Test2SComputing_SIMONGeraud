package model;

public record RadarConfiguration(
		double sensorDistRangeMin,
	    double sensorDistRangeMax,
	    double sensorPuisRangeMin,
	    double sensorPuisRangeMax,
	    double maxEchoSpeed,
	    int firstEchoDelay,
	    int nextEchoDelay,
	    int powerDelay
		) {}
