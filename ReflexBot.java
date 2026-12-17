package com.wntgamecheet.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Orbit-release reflex bot for "planet hopping" games.
 * The comet circles a planet; a tap launches it along its current heading.
 * We track the comet on every frame, fit its circle, and tap just before its
 * heading points at the next planet (found from the trail of yellow sparkles).
 * Pure Java (no Android classes) so it can be tested off-device.
 */
public class ReflexBot {
    public interface Tapper { void tap(float fx, float fy, int ms, long delayMs); }
    public interface Logger { void log(String s); }

    public long leadMs = 150;
    /** when true the bot learns the best lead time from its own hits and misses */
    public boolean autoLead = true;
    /** when true the bot taps start / "again" by itself after a game over */
    public boolean autoRestart = true;
    public Runnable onStats;
    private static final int[] LEADS = {80, 120, 160, 200, 240, 280};
    private final int[] ok = new int[LEADS.length], tries = new int[LEADS.length];
    private int nextIdx = 3;
    private boolean awaiting = false;
    private int awaitIdx = 0;
    private long awaitTime = 0;
    private double awaitCx = 0, awaitCy = 0;

    private final Tapper tapper;
    private final Logger logger;
    private final ArrayList<double[]> hist = new ArrayList<>(); // t(ms), x, y
    private long pendingUntil = 0, lastTapAt = 0, lastOrbitAt = 0, lastLog = 0;
    private boolean[] mask = new boolean[0];
    private int[] stack = new int[0];

    public ReflexBot(Tapper tapper, Logger logger, long nowMs) {
        this.tapper = tapper;
        this.logger = logger;
        this.lastOrbitAt = nowMs;
        this.lastTapAt = nowMs;
    }

    public void reset(long nowMs) {
        hist.clear();
        pendingUntil = 0;
        lastOrbitAt = nowMs;
        lastTapAt = nowMs;
    }

    /** buf: RGBA bytes, w x h, rowStride rs, pixelStride ps */
    public void process(byte[] buf, int w, int h, int rs, int ps, long now) {
        double f = w / 360.0;
        int y0 = (int) (0.082 * h), y1 = (int) (0.687 * h);
        if (mask.length < w * h) { mask = new boolean[w * h]; stack = new int[w * h]; }

        // --- comet mask ---
        for (int y = y0; y < y1; y++) {
            int row = y * rs;
            for (int x = 0; x < w; x++) {
                int i = row + x * ps;
                int r = buf[i] & 255, g = buf[i + 1] & 255, b = buf[i + 2] & 255;
                mask[y * w + x] = r > 235 && g > 85 && g < 215 && b < 105;
            }
        }
        List<double[]> comets = components(w, y0, y1, 60 * f * f, 700 * f * f, 50 * f, 60 * f, 0.3);
        double[] pick = null;
        if (comets.size() == 1) pick = comets.get(0);
        else if (comets.size() > 1 && !hist.isEmpty()) {
            double[] lastH = hist.get(hist.size() - 1);
            double best = 1e9;
            for (double[] c : comets) {
                double d = Math.hypot(c[0] - lastH[1], c[1] - lastH[2]);
                if (d < best) { best = d; pick = c; }
            }
            if (best > 40 * f) pick = null;
        }
        if (pick != null) hist.add(new double[]{now, pick[0], pick[1]});
        while (!hist.isEmpty() && now - hist.get(0)[0] > 1100) hist.remove(0);

        // --- idle handling: nothing orbiting for a while -> tap to start / "again" ---
        Result res = analyse(buf, w, h, rs, ps, f, y0, y1);
        if (res != null) {
            lastOrbitAt = now;
            long tl = (long) hist.get(hist.size() - 1)[0];
            if (awaiting && now - awaitTime > 700) {
                if (Math.hypot(res.cx - awaitCx, res.cy - awaitCy) > 1.2 * res.R) outcome(true);
                else if (now - awaitTime > 4200) outcome(false);
            }
            long useLead = autoLead ? LEADS[nextIdx] : leadMs;
            double fireAt = tl + res.tRel * 1000.0 - useLead;
            double dt = fireAt - now;
            if (now > pendingUntil && dt <= 450 && dt >= -60 && res.tRel < 50) {
                long delay = (long) Math.max(0, dt);
                tapper.tap(0.5f, 0.6f, 40, delay);
                pendingUntil = now + 900;
                lastTapAt = now + delay;
                if (autoLead) { awaiting = true; awaitIdx = nextIdx; awaitTime = now + delay; awaitCx = res.cx; awaitCy = res.cy; }
                hist.clear();
                logger.log(String.format("TAP in %dms (lead %d, R=%.0f, w=%.0f deg/s)", delay, useLead, res.R / f, Math.toDegrees(res.w)));
            } else if (now - lastLog > 1500) {
                lastLog = now;
                logger.log(String.format("orbit R=%.0f w=%.0f deg/s next tap in %.2fs", res.R / f, Math.toDegrees(res.w), res.tRel));
            }
        } else {
            idle(now);
        }
    }

    /** nothing orbiting for a while -> tap to start the game / press "again" */
    public void idle(long now) {
        if (awaiting && now - awaitTime > 4200) outcome(false);
        if (!autoRestart) return;
        if (now - lastOrbitAt > 4500 && now - lastTapAt > 5000) {
            tapper.tap(0.5f, 0.8f, 40, 0);
            lastTapAt = now;
            lastOrbitAt = now;
            logger.log("idle -> start/again tap");
        }
    }

    private static class Result { double tRel, R, w, e, cx, cy; }

    private Result analyse(byte[] buf, int w, int h, int rs, int ps, double f, int y0, int y1) {
        int n = hist.size();
        if (n < 6) return null;
        double[] t = new double[n], th = new double[n];
        double[] xs = new double[n], ys = new double[n];
        for (int i = 0; i < n; i++) { t[i] = (hist.get(i)[0] - hist.get(0)[0]) / 1000.0; xs[i] = hist.get(i)[1]; ys[i] = hist.get(i)[2]; }
        double[] c = fitCircle(xs, ys);
        if (c == null) return null;
        double cx = c[0], cy = c[1], R = c[2], res = c[3];
        if (R < 28 * f || R > 85 * f || res > 6 * f) return null;
        double prev = 0;
        for (int i = 0; i < n; i++) {
            double a = Math.atan2(ys[i] - cy, xs[i] - cx);
            if (i > 0) { while (a - prev > Math.PI) a -= 2 * Math.PI; while (a - prev < -Math.PI) a += 2 * Math.PI; }
            th[i] = a; prev = a;
        }
        double span = Math.abs(th[n - 1] - th[0]);
        if (span < 0.7) return null;
        double w1 = slope(t, th);
        if (Math.abs(w1) < 0.8 || Math.abs(w1) > 3.0) return null;

        // --- target direction from the sparkle trail ---
        for (int y = y0; y < y1; y++) {
            int row = y * rs;
            for (int x = 0; x < w; x++) {
                int i = row + x * ps;
                int r = buf[i] & 255, g = buf[i + 1] & 255, b = buf[i + 2] & 255;
                mask[y * w + x] = r > 225 && g > 160 && g < 235 && b < 130 && (r - b) > 110;
            }
        }
        List<double[]> sp = components(w, y0, y1, 6 * f * f, 70 * f * f, 14 * f, 14 * f, 0.0);
        List<double[]> cand = new ArrayList<>();
        for (double[] s : sp) {
            double d = Math.hypot(s[0] - cx, s[1] - cy);
            if (d > 1.5 * R && s[1] < cy + 10 * f) cand.add(new double[]{d, s[0], s[1]});
        }
        cand.sort((a, b) -> Double.compare(a[0], b[0]));
        double tx, ty;
        if (cand.size() >= 2) {
            int k = Math.min(3, cand.size());
            tx = 0; ty = 0;
            for (int i = 0; i < k; i++) { tx += cand.get(i)[1]; ty += cand.get(i)[2]; }
            tx /= k; ty /= k;
        } else { tx = cx; ty = cy - 300 * f; }

        double px = xs[n - 1], py = ys[n - 1];
        double ht = Math.atan2(ty - py, tx - px);
        double sgn = w1 > 0 ? 1 : -1;
        double hd = th[n - 1] + sgn * Math.PI / 2;
        double e = wrap(hd - ht);
        // simulate the comet forward on its circle and find when its heading points at the target
        double step = 0.02, period = 2 * Math.PI / Math.abs(w1), tRel = 99, prevE = Double.NaN;
        for (double tau = -0.15; tau <= period + 0.1; tau += step) {
            double ang = th[n - 1] + w1 * tau;
            double qx = cx + R * Math.cos(ang), qy = cy + R * Math.sin(ang);
            double ee = wrap(ang + sgn * Math.PI / 2 - Math.atan2(ty - qy, tx - qx));
            if (!Double.isNaN(prevE) && Math.abs(ee) < 1.0 && Math.abs(prevE) < 1.0
                    && ((prevE < 0 && ee >= 0) || (prevE > 0 && ee <= 0))) {
                tRel = tau - step * Math.abs(ee) / (Math.abs(ee) + Math.abs(prevE));
                break;
            }
            prevE = ee;
        }
        Result r = new Result();
        r.tRel = tRel; r.R = R; r.w = w1; r.e = e; r.cx = cx; r.cy = cy;
        return r;
    }

    private int pickLead() {
        int best = 0;
        double bs = -1;
        for (int i = 0; i < LEADS.length; i++) {
            double sc = (ok[i] + 1.0) / (tries[i] + 2.0);
            if (sc > bs) { bs = sc; best = i; }
        }
        if (Math.random() < 0.25) best = Math.max(0, Math.min(LEADS.length - 1, best + (Math.random() < 0.5 ? -1 : 1)));
        return best;
    }

    private void outcome(boolean success) {
        if (!awaiting) return;
        awaiting = false;
        tries[awaitIdx]++;
        if (success) ok[awaitIdx]++;
        if (tries[awaitIdx] > 40) { ok[awaitIdx] /= 2; tries[awaitIdx] /= 2; }
        logger.log((success ? "hit " : "miss ") + "lead " + LEADS[awaitIdx] + "ms -> " + ok[awaitIdx] + "/" + tries[awaitIdx]);
        nextIdx = pickLead();
        if (onStats != null) onStats.run();
    }

    public String exportStats() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < LEADS.length; i++) sb.append(ok[i]).append(',').append(tries[i]).append(';');
        return sb.toString();
    }

    public void importStats(String s) {
        try {
            String[] p = s.split(";");
            for (int i = 0; i < LEADS.length && i < p.length; i++) {
                String[] q = p[i].split(",");
                ok[i] = Integer.parseInt(q[0]);
                tries[i] = Integer.parseInt(q[1]);
            }
        } catch (Exception ignored) { }
        nextIdx = pickLead();
    }

    private static double wrap(double a) {
        while (a > Math.PI) a -= 2 * Math.PI;
        while (a < -Math.PI) a += 2 * Math.PI;
        return a;
    }

    private static double slope(double[] x, double[] y) {
        int n = x.length;
        double mx = 0, my = 0;
        for (int i = 0; i < n; i++) { mx += x[i]; my += y[i]; }
        mx /= n; my /= n;
        double num = 0, den = 0;
        for (int i = 0; i < n; i++) { num += (x[i] - mx) * (y[i] - my); den += (x[i] - mx) * (x[i] - mx); }
        return den == 0 ? 0 : num / den;
    }

    /** algebraic least-squares circle fit; returns {cx, cy, R, maxResidual} */
    private static double[] fitCircle(double[] x, double[] y) {
        int n = x.length;
        double[][] m = new double[3][4];
        for (int i = 0; i < n; i++) {
            double[] a = {2 * x[i], 2 * y[i], 1};
            double bb = x[i] * x[i] + y[i] * y[i];
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 3; c++) m[r][c] += a[r] * a[c];
                m[r][3] += a[r] * bb;
            }
        }
        for (int col = 0; col < 3; col++) {
            int piv = col;
            for (int r = col + 1; r < 3; r++) if (Math.abs(m[r][col]) > Math.abs(m[piv][col])) piv = r;
            if (Math.abs(m[piv][col]) < 1e-9) return null;
            double[] tmp = m[col]; m[col] = m[piv]; m[piv] = tmp;
            for (int r = 0; r < 3; r++) {
                if (r == col) continue;
                double fct = m[r][col] / m[col][col];
                for (int c = col; c < 4; c++) m[r][c] -= fct * m[col][c];
            }
        }
        double cx = m[0][3] / m[0][0], cy = m[1][3] / m[1][1], k = m[2][3] / m[2][2];
        double R2 = k + cx * cx + cy * cy;
        if (R2 <= 0) return null;
        double R = Math.sqrt(R2), worst = 0;
        for (int i = 0; i < n; i++) worst = Math.max(worst, Math.abs(Math.hypot(x[i] - cx, y[i] - cy) - R));
        return new double[]{cx, cy, R, worst};
    }

    /** connected components over mask rows [y0,y1); returns {cx, cy, area} for blobs passing the filters. Clears the mask. */
    private List<double[]> components(int w, int y0, int y1, double amin, double amax, double wmax, double hmax, double fillMin) {
        List<double[]> out = new ArrayList<>();
        for (int y = y0; y < y1; y++) {
            for (int x = 0; x < w; x++) {
                int idx = y * w + x;
                if (!mask[idx]) continue;
                int sp = 0;
                stack[sp++] = idx;
                mask[idx] = false;
                int area = 0, minx = x, maxx = x, miny = y, maxy = y;
                double sx = 0, sy = 0;
                while (sp > 0) {
                    int p = stack[--sp];
                    int py = p / w, px = p - py * w;
                    area++; sx += px; sy += py;
                    if (px < minx) minx = px; if (px > maxx) maxx = px;
                    if (py < miny) miny = py; if (py > maxy) maxy = py;
                    for (int dy = -1; dy <= 1; dy++) {
                        int ny = py + dy;
                        if (ny < y0 || ny >= y1) continue;
                        for (int dx = -1; dx <= 1; dx++) {
                            int nx = px + dx;
                            if (nx < 0 || nx >= w) continue;
                            int q = ny * w + nx;
                            if (mask[q]) { mask[q] = false; stack[sp++] = q; }
                        }
                    }
                }
                int bw = maxx - minx + 1, bh = maxy - miny + 1;
                if (area >= amin && area <= amax && bw <= wmax && bh <= hmax && area / (double) (bw * bh) > fillMin)
                    out.add(new double[]{sx / area, sy / area, area});
            }
        }
        return out;
    }
}
