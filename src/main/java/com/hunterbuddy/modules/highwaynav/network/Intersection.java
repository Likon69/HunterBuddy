package com.hunterbuddy.modules.highwaynav.network;

import java.util.List;

public record Intersection(Vec2d pos, List<Highway> highways) {}
