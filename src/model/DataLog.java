package model;

import java.time.LocalTime;

public record DataLog(
		LocalTime timestamp,
	    SensorName sensor,
	    double value,
	    int control
	    ) {}
