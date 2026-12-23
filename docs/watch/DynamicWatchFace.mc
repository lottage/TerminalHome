// Companion Garmin Connect IQ (Monkey C) Dynamic WatchFace for Instinct 2 (176x176 monochrome + subscreen)
// Drop into stonesage-watch/source/DynamicWatchFace.mc
//
// Features:
// - Dynamically adapts layout density to active agent count (0 = STBY, 1-2 = FOCUS, 3-4 = 2x2 NANO, 5+ = MATRIX)
// - Draws crisp 1-bit custom geometric symbols (Coord diamond, Worker box, Boost bolt, Computer house, Grove petals)
// - Uses FONT_XTINY nano labels + Instinct 2 upper-right subscreen for active agent count or "!N" approval badge
// - Consumes the exact stonesage-watch/bridge `k: "st"` (agents) and `k: "use"` (metrics: tps, act, tot, ask) payloads

using Toybox.WatchUi;
using Toybox.Graphics;
using Toybox.System;
using Toybox.Lang;

class DynamicWatchFace extends WatchUi.WatchFace {
    // Updated by your Background/Comms service from stonesage-watch/bridge:
    // Each entry: {"p" => "coordinator", "s" => "run"|"wait"|"err"|"idle", "t" => "detail", "pr" => 0..100}
    var mAgents as Lang.Array = [];
    var mTps as Lang.Float or Null = null;
    var mPendingAsks as Lang.Number = 0;

    function initialize() {
        WatchFace.initialize();
    }

    function applyBridgeEvent(evt as Lang.Dictionary) as Void {
        var k = evt["k"];
        if (k != null && k.equals("st")) {
            var a = evt["a"];
            if (a instanceof Lang.Array) {
                mAgents = a;
            }
        } else if (k != null && k.equals("use")) {
            var m = evt["m"];
            if (m instanceof Lang.Dictionary) {
                if (m["tps"] != null) { mTps = m["tps"].toFloat(); }
                if (m["ask"] != null) { mPendingAsks = m["ask"].toNumber(); }
            }
        }
        WatchUi.requestUpdate();
    }

    function onUpdate(dc as Graphics.Dc) as Void {
        var w = dc.getWidth();
        var h = dc.getHeight();
        dc.setColor(Graphics.COLOR_BLACK, Graphics.COLOR_BLACK);
        dc.clear();
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);

        // 1. Collect active agents (run or wait)
        var active = [];
        for (var i = 0; i < mAgents.size(); i++) {
            var a = mAgents[i];
            var st = a["s"];
            if (st != null && (st.equals("run") || st.equals("wait"))) {
                active.add(a);
            }
        }
        var display = active.size() > 0 ? active : mAgents;
        var activeCount = active.size();

        // 2. Top-left condensed clock + tps nano line
        var clock = System.getClockTime();
        var timeStr = clock.hour.format("%02d") + ":" + clock.min.format("%02d");
        dc.drawText(16, 14, Graphics.FONT_MEDIUM, timeStr, Graphics.TEXT_JUSTIFY_LEFT);
        var tpsStr = (mTps != null) ? (mTps.format("%.0f") + "t/s") : "t/s:--";
        dc.drawText(16, 42, Graphics.FONT_XTINY, tpsStr, Graphics.TEXT_JUSTIFY_LEFT);

        // 3. Instinct 2 upper-right subscreen badge (center ~142, 34 on 176x176)
        var subText = (mPendingAsks > 0) ? ("!" + mPendingAsks.toString()) : (activeCount.toString() + "A");
        dc.drawText(w - 34, 24, Graphics.FONT_SMALL, subText, Graphics.TEXT_JUSTIFY_CENTER);

        // 4. Center dynamic agent zone (y = 66 .. 146)
        if (display.size() == 0) {
            dc.drawText(w / 2, 98, Graphics.FONT_XTINY, "STACK IDLE", Graphics.TEXT_JUSTIFY_CENTER);
        } else if (display.size() <= 2) {
            // FOCUS MODE: 1-2 agents with full symbol + 3-char tag + status + optional progress bar
            for (var i = 0; i < display.size(); i++) {
                var y = 76 + (i * 28);
                drawAgentRow(dc, 22, y, display[i], w - 44);
            }
        } else if (display.size() <= 4) {
            // 2x2 NANO GRID: 3-4 agents
            for (var i = 0; i < display.size(); i++) {
                var col = i % 2;
                var row = i / 2;
                var x = (col == 0) ? 18 : (w / 2 + 4);
                var y = 76 + (row * 26);
                drawAgentCell(dc, x, y, display[i]);
            }
        } else {
            // ULTRA-CONDENSED MATRIX: 5-8 agents in 2 rows of 4 custom 1-bit symbols
            var limit = display.size() < 8 ? display.size() : 8;
            for (var i = 0; i < limit; i++) {
                var col = i % 4;
                var row = i / 4;
                var x = 24 + (col * 38);
                var y = 76 + (row * 30);
                drawAgentMicro(dc, x, y, display[i]);
            }
        }

        // 5. Bottom condensed footer
        var footer = "A:" + activeCount.toString() + "/" + mAgents.size().toString();
        dc.drawText(w / 2, h - 22, Graphics.FONT_XTINY, footer, Graphics.TEXT_JUSTIFY_CENTER);
    }

    hidden function drawAgentRow(dc as Graphics.Dc, x as Lang.Number, y as Lang.Number, agent as Lang.Dictionary, maxW as Lang.Number) as Void {
        var name = agent["p"] != null ? agent["p"].toString() : "agt";
        var st = agent["s"] != null ? agent["s"].toString() : "idle";
        drawSymbol(dc, x + 6, y + 7, name, 6);
        var label = shortTag(name) + " " + statusChar(st);
        dc.drawText(x + 18, y, Graphics.FONT_XTINY, label, Graphics.TEXT_JUSTIFY_LEFT);
        if (agent["pr"] != null) {
            var pr = agent["pr"].toNumber();
            var barW = maxW - 76;
            if (barW > 16) {
                dc.drawRectangle(x + 74, y + 5, barW, 5);
                var fillW = (barW * pr) / 100;
                if (fillW > 0) { dc.fillRectangle(x + 74, y + 5, fillW, 5); }
            }
        }
    }

    hidden function drawAgentCell(dc as Graphics.Dc, x as Lang.Number, y as Lang.Number, agent as Lang.Dictionary) as Void {
        var name = agent["p"] != null ? agent["p"].toString() : "agt";
        var st = agent["s"] != null ? agent["s"].toString() : "idle";
        drawSymbol(dc, x + 5, y + 7, name, 5);
        dc.drawText(x + 14, y, Graphics.FONT_XTINY, shortTag(name) + statusChar(st), Graphics.TEXT_JUSTIFY_LEFT);
    }

    hidden function drawAgentMicro(dc as Graphics.Dc, cx as Lang.Number, y as Lang.Number, agent as Lang.Dictionary) as Void {
        var name = agent["p"] != null ? agent["p"].toString() : "agt";
        var st = agent["s"] != null ? agent["s"].toString() : "idle";
        drawSymbol(dc, cx, y + 6, name, 5);
        dc.drawText(cx, y + 13, Graphics.FONT_XTINY, statusChar(st), Graphics.TEXT_JUSTIFY_CENTER);
    }

    hidden function drawSymbol(dc as Graphics.Dc, cx as Lang.Number, cy as Lang.Number, name as Lang.String, r as Lang.Number) as Void {
        if (name.equals("coordinator")) {
            dc.drawLine(cx, cy - r, cx + r, cy);
            dc.drawLine(cx + r, cy, cx, cy + r);
            dc.drawLine(cx, cy + r, cx - r, cy);
            dc.drawLine(cx - r, cy, cx, cy - r);
            dc.fillCircle(cx, cy, 1);
        } else if (name.equals("worker")) {
            dc.drawRectangle(cx - r, cy - r, r * 2, r * 2);
            dc.fillCircle(cx, cy, 1);
        } else if (name.equals("boost")) {
            dc.drawLine(cx + 1, cy - r, cx - r + 1, cy + 1);
            dc.drawLine(cx - r + 1, cy + 1, cx + r - 1, cy - 1);
            dc.drawLine(cx + r - 1, cy - 1, cx - 1, cy + r);
        } else if (name.equals("computer") || name.equals("courage-computer")) {
            dc.drawLine(cx, cy - r, cx + r, cy);
            dc.drawLine(cx, cy - r, cx - r, cy);
            dc.drawRectangle(cx - r + 1, cy, (r - 1) * 2, r);
        } else if (name.equals("grove")) {
            dc.fillCircle(cx, cy - r + 1, 1);
            dc.fillCircle(cx, cy + r - 1, 1);
            dc.fillCircle(cx - r + 1, cy, 1);
            dc.fillCircle(cx + r - 1, cy, 1);
        } else {
            dc.drawCircle(cx, cy, r);
            dc.fillCircle(cx, cy, 1);
        }
    }

    hidden function shortTag(name as Lang.String) as Lang.String {
        if (name.equals("coordinator")) { return "CRD"; }
        if (name.equals("worker")) { return "WRK"; }
        if (name.equals("vision")) { return "VIS"; }
        if (name.equals("boost")) { return "BST"; }
        if (name.equals("frontier")) { return "FRT"; }
        if (name.equals("computer") || name.equals("courage-computer")) { return "CMP"; }
        if (name.equals("grove")) { return "GRV"; }
        return name.substring(0, name.length() < 3 ? name.length() : 3).toUpper();
    }

    hidden function statusChar(st as Lang.String) as Lang.String {
        if (st.equals("run")) { return ">"; }
        if (st.equals("wait")) { return "!"; }
        if (st.equals("err")) { return "X"; }
        return ".";
    }
}
