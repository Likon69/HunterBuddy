package com.hunterbuddy.behavior.hunter.regear.site;

final class HunterBoxSiteReport {
    private String last;

    String failed(String ground, int rejected, int portalNear, int doesNotFit) {
        String line = "REGEAR_BOX_NO_SITE ground=" + ground + " rejected=" + rejected + " portalNear=" + portalNear + " doesNotFit=" + doesNotFit;
        if (line.equals(last)) return null;
        last = line;
        return line;
    }

    void found() { last = null; }
}
