package com.hunterbuddy.behavior.hunter;

import java.util.UUID;

public record HunterSighting(UUID id, double x, double z, long now) {}
