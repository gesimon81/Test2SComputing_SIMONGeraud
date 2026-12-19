package config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import model.RadarConfiguration;

public class RadarConfigurationLoader {

    public static RadarConfiguration load(String filePath) throws IOException {
        Properties properties = new Properties();

        try (InputStream input = Files.newInputStream(Path.of(filePath))) {
            properties.load(input);
        }

        //TODO Adding control to avoid impossible configuration
        
        return new RadarConfiguration(
            Double.parseDouble(properties.getProperty("sensor.dist.range.min")),
            Double.parseDouble(properties.getProperty("sensor.dist.range.max")),
            Double.parseDouble(properties.getProperty("sensor.puis.range.min")),
            Double.parseDouble(properties.getProperty("sensor.puis.range.max")),
            Double.parseDouble(properties.getProperty("tracking.max.echo.speed")),
            Integer.parseInt(properties.getProperty("tracking.first.echo.delay")),
            Integer.parseInt(properties.getProperty("tracking.next.echo.delay")),
            Integer.parseInt(properties.getProperty("tracking.power.delay"))
        );
    }
}