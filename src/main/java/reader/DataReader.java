package reader;

import java.io.IOException;
import java.util.Optional;

import model.DataLog;

/**
 * Interface used as abstraction of the ways to fetch data from the source
 */
public interface DataReader extends AutoCloseable {

	Optional<DataLog> readNext() throws IOException;
	
	@Override
    void close() throws IOException;
}
