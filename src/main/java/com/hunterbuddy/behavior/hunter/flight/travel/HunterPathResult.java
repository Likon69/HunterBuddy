package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import java.util.function.Function;

public sealed interface HunterPathResult<T> {
    record Ready<T>(T value) implements HunterPathResult<T> {}
    record Pending<T>() implements HunterPathResult<T> {}
    record None<T>(HunterPathReason reason) implements HunterPathResult<T> {}

    default <R> HunterPathResult<R> map(Function<T, R> mapper) {
        return switch (this) {
            case Ready<T> ready -> new Ready<>(mapper.apply(ready.value()));
            case Pending<T> pending -> new Pending<>();
            case None<T> none -> new None<>(none.reason());
        };
    }

    default T require() {
        return switch (this) {
            case Ready<T> ready -> ready.value();
            case Pending<T> pending -> throw new OperationFailure(FailureCode.BUDGET, "flight path calculation pending");
            case None<T> none -> throw none.reason().failure();
        };
    }
}
