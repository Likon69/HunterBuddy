package com.hunterbuddy.modules.highwaynav.route;

import com.hunterbuddy.modules.highwaynav.network.Highway;
import com.hunterbuddy.modules.highwaynav.network.Vec2d;

public record Leg(Vec2d from, Vec2d to, Highway highway, double distance) {}
