package com.avnagems.api.order;

/**
 * Optional inputs carried into an admin status transition
 * ({@code OrderService.transition}). Today only the FULFILLED → SHIPPED
 * transition consumes them: it requires a non-blank {@code trackingRef} and
 * {@code courier}, each at most 120 characters (Requirement 9.3). Every other
 * transition ignores both fields — pass {@link #NONE}.
 *
 * @param trackingRef the shipment tracking reference (SHIPPED only)
 * @param courier     the courier / carrier name (SHIPPED only)
 */
public record TransitionArgs(String trackingRef, String courier) {

    /** No-argument marker for transitions that carry no inputs. */
    public static final TransitionArgs NONE = new TransitionArgs(null, null);
}
