package com.hunterbuddy.modules.highwaynav.trip;

import com.hunterbuddy.modules.highwaynav.drive.NavigatorConfig;

public record TripOptions(boolean renderPath, boolean showLabel, ArrivalAction onArrival, NavigatorConfig navigator) {}
