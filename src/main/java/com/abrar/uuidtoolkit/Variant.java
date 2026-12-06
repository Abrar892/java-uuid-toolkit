package com.abrar.uuidtoolkit;

/**
 * The variant of a UUID, decoded from the most-significant bits of the
 * {@code clock_seq_hi_and_reserved} octet (RFC 9562, section 4.2).
 */
public enum Variant {

    /** Reserved for NCS backward compatibility: variant bits {@code 0xx}. */
    NCS("NCS (reserved, 0xx)"),

    /** The variant defined by RFC 9562 (and its predecessors): bits {@code 10x}. */
    RFC_9562("RFC 9562 (10x)"),

    /** Reserved for Microsoft GUID compatibility: bits {@code 110}. */
    MICROSOFT("Microsoft GUID (110)"),

    /** Reserved for future definition: bits {@code 111}. */
    FUTURE("Reserved for future use (111)");

    private final String label;

    Variant(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
