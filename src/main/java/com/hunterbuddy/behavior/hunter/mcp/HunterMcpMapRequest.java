package com.hunterbuddy.behavior.hunter.mcp;

import java.util.OptionalInt;
import java.util.OptionalLong;

public record HunterMcpMapRequest(String dimension, OptionalInt radius, OptionalLong x, OptionalLong z, int points) {}
