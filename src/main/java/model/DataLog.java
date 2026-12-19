package model;

import java.time.LocalTime;

public record DataLog(
		LocalTime timestamp,
	    SensorName sensor,
	    Double value,
	    Integer control,
	    String log
	    ) {}

