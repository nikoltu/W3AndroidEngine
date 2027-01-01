package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * On an empty {@link CAbility#onTick}: a unit does not call it. An ability that overrides the method is called again
 * unless its own is marked too.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface NothingEachStep {
}
