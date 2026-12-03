package li.cil.oc.api.machine;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** OpenComputers 1.8.9 API signature stub (compile only, never packed). */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Callback {
    String value() default "";
    boolean direct() default false;
    int limit() default Integer.MAX_VALUE;
    String doc() default "";
    boolean getter() default false;
    boolean setter() default false;
}
