package io.github.suvalydey2171.codesense.profiler;

import java.util.Comparator;
import java.util.List;
import java.util.function.IntToDoubleFunction;

/** Compare predictions for sizes excluded from the regression. */
public final class CurveFitter {
    private static final List<Model> MODELS = List.of(
            new Model("O(1)", n -> 1),
            new Model("O(log n)", Math::log),
            new Model("O(n)", n -> n),
            new Model("O(n log n)", n -> n * Math.log(n)),
            new Model("O(n^2)", n -> (double) n * n),
            new Model("O(n^3)", n -> (double) n * n * n),
            new Model("O(2^n)", n -> Math.scalb(1.0, n)));

    public Fit fit(List<Measurement> measurements) {
        return fit(measurements, MeasurementMode.TIMING);
    }

    public Fit fit(List<Measurement> measurements, MeasurementMode mode) {
        List<Measurement> sorted = measurements.stream()
                .filter(m -> m.mode() == mode && m.median().isPresent())
                .sorted(Comparator.comparingInt(Measurement::size)).toList();
        int count = sorted.size();
        if (count < 4 || sorted.getFirst().size() < 1
                || sorted.stream().map(Measurement::size).distinct().count() != count) {
            throw new IllegalArgumentException("Need at least four distinct positive sizes");
        }
        List<Measurement> data = sorted.subList(Math.min(count / 4, count - 4), count);
        double[] y = data.stream().mapToDouble(m -> m.median().orElseThrow()).toArray();
        double mean = java.util.Arrays.stream(y).average().orElseThrow();
        double variation = 0;
        double noise = 0;
        for (int i = 0; i < y.length; i++) {
            variation += square(y[i] - mean);
            noise += square(data.get(i).medianAbsoluteDeviation().orElseThrow());
        }
        boolean smallLadder = data.getLast().size() <= 60;
        List<Score> scores = MODELS.stream()
                .filter(model -> smallLadder || !model.name.equals("O(2^n)"))
                .map(model -> evaluate(model, data, y))
                .sorted(Comparator.comparingDouble(Score::error)).toList();
        Score best = scores.getFirst();
        Score next = scores.get(1);
        double error = variation == 0 ? 0 : best.error / variation;
        String reason = null;
        if (variation == 0 || variation <= 4 * noise) reason = "growth indistinguishable from noise or a flat series";
        else if (best.line.slope <= 0 || error > 0.1) reason = "no reliable increasing fit";
        else if (next.error <= best.error * 1.25 + noise) reason = "close alternative " + next.name;
        String verdict = reason == null ? best.name : "INCONCLUSIVE";
        if (reason == null) reason = "lowest prediction error";
        return new Fit(verdict, best.name, best.line.intercept, best.line.slope, error,
                reason, data.getFirst().size(), data.size(), logSlope(data, y));
    }

    // Independent diagnostic for power-law growth. Zero counts cannot be logged.
    private java.util.Optional<Slope> logSlope(List<Measurement> data, double[] values) {
        if (java.util.Arrays.stream(values).anyMatch(y -> y <= 0)) return java.util.Optional.empty();
        double[] x = data.stream().mapToDouble(m -> Math.log(m.size())).toArray();
        double[] y = java.util.Arrays.stream(values).map(Math::log).toArray();
        Line line = regress(x, y, -1, false);
        double mean = java.util.Arrays.stream(x).average().orElseThrow();
        double variance = 0, residual = 0;
        for (int i = 0; i < x.length; i++) {
            variance += square(x[i] - mean);
            residual += square(y[i] - line.intercept - line.slope * x[i]);
        }
        int df = x.length - 2;
        // Two-sided 95% Student t critical values, rounded up for larger df.
        double[] critical = {0, 0, 4.303, 3.183, 2.777, 2.571, 2.447, 2.365, 2.307, 2.263, 2.229};
        double margin = critical[Math.min(df, 10)] * Math.sqrt(residual / (df * variance));
        return java.util.Optional.of(new Slope(line.slope, margin));
    }

    private Score evaluate(Model model, List<Measurement> data, double[] y) {
        double[] x = data.stream().mapToDouble(m -> model.growth.applyAsDouble(m.size())).toArray();
        double error = 0;
        for (int i = 0; i < x.length; i++) {
            Line line = regress(x, y, i, true);
            error += square(y[i] - (line.intercept + line.slope * x[i]));
        }
        return new Score(model.name, regress(x, y, -1, true), error);
    }

    private Line regress(double[] x, double[] y, int excluded, boolean nonnegative) {
        int count = 0;
        double meanX = 0, meanY = 0;
        for (int i = 0; i < x.length; i++) {
            if (i == excluded) continue;
            count++;
            meanX += (x[i] - meanX) / count;
            meanY += (y[i] - meanY) / count;
        }
        double covariance = 0, variance = 0;
        for (int i = 0; i < x.length; i++) {
            if (i == excluded) continue;
            covariance += (x[i] - meanX) * (y[i] - meanY);
            variance += square(x[i] - meanX);
        }
        double slope = variance == 0 ? 0 : covariance / variance;
        if (nonnegative) slope = Math.max(0, slope);
        return new Line(meanY - slope * meanX, slope);
    }

    private static double square(double value) { return value * value; }

    private record Model(String name, IntToDoubleFunction growth) { }
    private record Line(double intercept, double slope) { }
    private record Score(String name, Line line, double error) { }

    public record Slope(double estimate, double margin) { }

    public record Fit(String model, String bestCandidate, double intercept, double coefficient,
                      double normalizedError, String reason, int firstSize, int sizeCount, java.util.Optional<Slope> slope) { }
}
