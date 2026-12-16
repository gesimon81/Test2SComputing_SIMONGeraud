package reader;

import model.DataLog;

/**
 * Interface used as abstraction of the ways to fetch data from the source
 */
public interface DataReader {

	DataLog readNext();
}
