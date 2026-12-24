package io.github.suvalydey2171.codesense.profiler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Fits a small set of one-dimensional growth models with least squares. */
public final class CurveFitter {
    public Fit fit(List<Measurement> timingMeasurements) {
        List<Measurement> data = timingMeasurements.stream()
                .filter(measurement -> measurement.mode() == MeasurementMode.TIMING && measurement.median().isPresent())
                .sorted(Comparator.comparingInt(Measurement::size)).toList();
        if (data.size() < 4) throw new IllegalArgumentException("At least four timing sizes are required to fit a curve");
        List<Model> models = List.of(
                new Model("O(1)", n -> 1.0),
                new Model("O(log n)", n -> Math.log(n)),
                new Model("O(n)", n -> n),
                new Model("O(n log n)", n -> n * Math.log(n)),
                new Model("O(n^2)", n -> (double) n * n));
        Fit bestCandidate = models.stream().map(model -> evaluate(data, model))
                .min(Comparator.comparingDouble(Fit::normalizedError)).orElseThrow();
        // A poor fit should be surfaced as inconclusive instead of overstating the candidate.
        return bestCandidate.normalizedError() > 0.001
                ? new Fit("INCONCLUSIVE", bestCandidate.bestCandidate(), bestCandidate.intercept(),
                        bestCandidate.coefficient(), bestCandidate.normalizedError())
                : bestCandidate;
    }

    private Fit evaluate(List<Measurement> data, Model model) {
        int count = data.size();
        double sumX = 0, sumY = 0, sumXX = 0, sumXY = 0;
        List<Double> xValues = new ArrayList<>(count);
        for (Measurement point : data) {
            double x = model.growth.apply(point.size());
            double y = point.median().orElseThrow();
            xValues.add(x);
            sumX += x; sumY += y; sumXX += x * x; sumXY += x * y;
        }
        double denominator = count * sumXX - sumX * sumX;
        double slope = denominator == 0 ? 0 : (count * sumXY - sumX * sumY) / denominator;
        double intercept = (sumY - slope * sumX) / count;
        double squaredError = 0;
        double scale = 0;
        for (int i = 0; i < count; i++) {
            double actual = data.get(i).median().orElseThrow();
            double predicted = intercept + slope * xValues.get(i);
            squaredError += (actual - predicted) * (actual - predicted);
            scale += actual * actual;
        }
        double normalized = scale == 0 ? squaredError : squaredError / scale;
        return new Fit(model.name, model.name, intercept, slope, normalized);
    }

    private record Model(String name, Growth growth) { }
    @FunctionalInterface private interface Growth { double apply(int n); }

    public record Fit(String model, String bestCandidate, double intercept,
                      double coefficient, double normalizedError) { }
}
