package com.hunterbuddy.behavior.core.progress;

import com.hunterbuddy.behavior.core.runtime.Sensors;

@FunctionalInterface
public interface ProgressSensor {
    double value(Sensors sensors);
}
