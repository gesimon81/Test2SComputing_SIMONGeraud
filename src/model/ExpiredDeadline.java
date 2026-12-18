package model;

import java.time.LocalTime;

public record ExpiredDeadline(
		LocalTime timestamp,
		DeadlineType type
		) {}
