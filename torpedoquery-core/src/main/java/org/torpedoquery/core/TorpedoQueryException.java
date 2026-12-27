package org.torpedoquery.core;

/**
 * <p>TorpedoQueryException class.</p>
 *
 * @author xjodoin
 * @version $Id: $Id
 */
public class TorpedoQueryException extends RuntimeException {

	/**
	 * <p>Constructor for TorpedoQueryException.</p>
	 *
	 * @param msg a {@link java.lang.String} object.
	 */
	public TorpedoQueryException(String msg) {
		super(msg);
	}

	/**
	 * Creates a {@code TorpedoQueryException} with a message and underlying cause.
	 *
	 * @param msg   error message
	 * @param cause underlying cause
	 */
	public TorpedoQueryException(String msg, Throwable cause) {
		super(msg, cause);
	}
	
}
