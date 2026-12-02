package org.example.backend.service;

import lombok.RequiredArgsConstructor;
import org.example.backend.config.OperationalConfigProperties;
import org.example.backend.dto.ProfitabilityDtos.*;
import org.example.backend.entity.*;
import org.example.backend.enums.*;
import org.example.backend.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TripProfitabilityService {

    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final TripRepository tripRepository;
    private final VehicleRepository vehicleRepository;
    private final FuelLogRepository fuelLogRepository;
    private final ExpenseRepository expenseRepository;
    private final MaintenanceLogRepository maintenanceLogRepository;
    private final FleetMetricsHelper metricsHelper;
    private final OperationalConfigProperties config;

    public TripProfitabilityDto calculateTripProfitability(Long tripId) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new RuntimeException("Trip not found with id: " + tripId));
        return computeForTrip(
                trip,
                fuelLogRepository.findByTripTripId(tripId),
                expenseRepository.findByTripTripId(tripId)
        );
    }

    public List<TripProfitabilityDto> getAllTripProfitabilities(LocalDate startDate, LocalDate endDate, Long vehicleId) {
        List<Trip> trips = filterTrips(tripRepository.findAll(), startDate, endDate, vehicleId);
        Map<Long, List<FuelLog>> fuelByTrip = fuelLogRepository.findAll().stream()
                .filter(f -> f.getTrip() != null)
                .collect(Collectors.groupingBy(f -> f.getTrip().getTripId()));
        Map<Long, List<Expense>> expensesByTrip = expenseRepository.findAll().stream()
                .filter(e -> e.getTrip() != null)
                .collect(Collectors.groupingBy(e -> e.getTrip().getTripId()));

        return trips.stream()
                .map(t -> computeForTrip(
                        t,
                        fuelByTrip.getOrDefault(t.getTripId(), List.of()),
                        expensesByTrip.getOrDefault(t.getTripId(), List.of())
                ))
                .sorted(Comparator.comparing(TripProfitabilityDto::tripId).reversed())
                .toList();
    }

    public FleetProfitabilityAnalyticsDto getFleetProfitabilityAnalytics(LocalDate startDate, LocalDate endDate, Long vehicleId) {
        List<TripProfitabilityDto> tripBreakdowns = getAllTripProfitabilities(startDate, endDate, vehicleId).stream()
                .filter(t -> !"CANCELLED".equals(t.status()))
                .toList();

        List<FuelLog> allFuelLogs = fuelLogRepository.findAll().stream()
                .filter(f -> inDateRange(f.getFuelDate(), startDate, endDate))
                .filter(f -> vehicleId == null || (f.getVehicle() != null && vehicleId.equals(f.getVehicle().getVehicleId())))
                .toList();

        List<Expense> allExpenses = expenseRepository.findAll().stream()
                .filter(e -> inDateRange(e.getExpenseDate(), startDate, endDate))
                .filter(e -> vehicleId == null || (e.getVehicle() != null && vehicleId.equals(e.getVehicle().getVehicleId())))
                .toList();

        List<MaintenanceLog> allMaint = maintenanceLogRepository.findAll().stream()
                .filter(m -> inDateRange(m.getStartDate(), startDate, endDate))
                .filter(m -> vehicleId == null || (m.getVehicle() != null && vehicleId.equals(m.getVehicle().getVehicleId())))
                .toList();

        BigDecimal totalRevenue = tripBreakdowns.stream()
                .map(TripProfitabilityDto::revenue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Actual recorded fleet costs from source tables (avoids double-counting trip-linked vs vehicle logs)
        BigDecimal totalFuelCost = allFuelLogs.stream()
                .map(f -> f.getCost() != null ? f.getCost() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalTripExpenses = allExpenses.stream()
                .map(e -> e.getAmount() != null ? e.getAmount() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalMaintCost = allMaint.stream()
                .map(m -> m.getCost() != null ? m.getCost() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalOperatingCost = totalFuelCost.add(totalTripExpenses).add(totalMaintCost).setScale(2, RoundingMode.HALF_UP);
        BigDecimal netProfit = totalRevenue.subtract(totalOperatingCost).setScale(2, RoundingMode.HALF_UP);

        double overallMargin = totalRevenue.compareTo(BigDecimal.ZERO) > 0
                ? FleetMetricsHelper.round2((netProfit.doubleValue() / totalRevenue.doubleValue()) * 100.0)
                : 0.0;

        double totalDist = tripBreakdowns.stream().mapToDouble(TripProfitabilityDto::distanceKm).sum();
        BigDecimal avgProfitPerKm = totalDist > 0
                ? netProfit.divide(BigDecimal.valueOf(totalDist), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        List<RouteProfitabilityDto> routeStats = aggregateRoutes(tripBreakdowns);
        List<RouteProfitabilityDto> mostProfitableRoutes = routeStats.stream()
                .sorted(Comparator.comparing(RouteProfitabilityDto::totalProfit).reversed())
                .limit(5)
                .toList();
        List<RouteProfitabilityDto> leastProfitableRoutes = routeStats.stream()
                .sorted(Comparator.comparing(RouteProfitabilityDto::totalProfit))
                .limit(5)
                .toList();

        List<VehicleProfitabilityDto> vehiclePerf = aggregateVehicles(tripBreakdowns, allMaint, vehicleId);
        List<TripProfitabilityDto> lossMakingTrips = tripBreakdowns.stream()
                .filter(t -> t.profitOrLoss().compareTo(BigDecimal.ZERO) < 0)
                .sorted(Comparator.comparing(TripProfitabilityDto::profitOrLoss))
                .toList();

        List<TrendPointDto> trends = buildMonthlyTrends(tripBreakdowns, allFuelLogs, allExpenses, allMaint);

        int completedCount = (int) tripBreakdowns.stream().filter(t -> "COMPLETED".equals(t.status())).count();

        return new FleetProfitabilityAnalyticsDto(
                tripBreakdowns.size(),
                completedCount,
                lossMakingTrips.size(),
                totalRevenue.setScale(2, RoundingMode.HALF_UP),
                totalFuelCost.setScale(2, RoundingMode.HALF_UP),
                totalTripExpenses.setScale(2, RoundingMode.HALF_UP),
                totalMaintCost.setScale(2, RoundingMode.HALF_UP),
                totalOperatingCost,
                netProfit,
                overallMargin,
                avgProfitPerKm,
                tripBreakdowns,
                mostProfitableRoutes,
                leastProfitableRoutes,
                vehiclePerf,
                lossMakingTrips,
                trends
        );
    }

    public TripProfitabilityDto computeForTrip(Trip trip, List<FuelLog> tripFuelLogs, List<Expense> tripExpenses) {
        Vehicle v = trip.getVehicle();
        Driver d = trip.getDriver();

        double distance = trip.getActualDistance() != null && trip.getActualDistance() > 0
                ? trip.getActualDistance()
                : (trip.getPlannedDistance() != null ? trip.getPlannedDistance() : 0.0);

        BigDecimal revenue = trip.getRevenue() != null ? trip.getRevenue() : BigDecimal.ZERO;

        BigDecimal actualFuelCost = tripFuelLogs.stream()
                .map(f -> f.getCost() != null ? f.getCost() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // If no linked fuel log exists on a completed trip, derive from recorded fuelConsumed without double counting
        if (actualFuelCost.compareTo(BigDecimal.ZERO) == 0
                && trip.getStatus() == TripStatus.COMPLETED
                && trip.getFuelConsumed() != null && trip.getFuelConsumed() > 0) {
            actualFuelCost = BigDecimal.valueOf(trip.getFuelConsumed() * config.getDefaultFuelPricePerLiter())
                    .setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal actualToll = sumExpensesByTypes(tripExpenses, Set.of(ExpenseType.TOLL));
        BigDecimal actualDriver = sumExpensesByTypes(tripExpenses, Set.of(ExpenseType.DRIVER_ALLOWANCE));
        BigDecimal actualOther = sumExpensesByTypes(tripExpenses, Set.of(
                ExpenseType.PARKING, ExpenseType.INSURANCE, ExpenseType.PERMIT,
                ExpenseType.TYRE, ExpenseType.CLEANING, ExpenseType.LOADING_UNLOADING, ExpenseType.OTHER
        ));

        BigDecimal actualRecordedCost = actualFuelCost.add(actualToll).add(actualDriver).add(actualOther)
                .setScale(2, RoundingMode.HALF_UP);

        FleetMetricsHelper.TripCostEstimate fallbackEst = (trip.getEstimatedTotalCost() == null && v != null)
                ? metricsHelper.estimateTripCosts(v, distance, trip.getCargoWeight() != null ? trip.getCargoWeight() : 0.0,
                        config.getDefaultFuelPricePerLiter(), List.of())
                : null;

        BigDecimal estFuel = trip.getEstimatedFuelCost() != null ? trip.getEstimatedFuelCost()
                : (fallbackEst != null ? fallbackEst.estimatedFuelCost() : BigDecimal.ZERO);
        BigDecimal estToll = trip.getEstimatedTollCost() != null ? trip.getEstimatedTollCost()
                : (fallbackEst != null ? fallbackEst.estimatedTollCost() : BigDecimal.ZERO);
        BigDecimal estDriver = trip.getEstimatedDriverAllowance() != null ? trip.getEstimatedDriverAllowance()
                : (fallbackEst != null ? fallbackEst.estimatedDriverAllowance() : BigDecimal.ZERO);
        BigDecimal estOther = trip.getEstimatedOtherCost() != null ? trip.getEstimatedOtherCost()
                : (fallbackEst != null ? fallbackEst.estimatedOtherCost() : BigDecimal.ZERO);
        BigDecimal estTotal = trip.getEstimatedTotalCost() != null ? trip.getEstimatedTotalCost()
                : estFuel.add(estToll).add(estDriver).add(estOther).setScale(2, RoundingMode.HALF_UP);

        boolean usingEstimatedOnly = actualRecordedCost.compareTo(BigDecimal.ZERO) == 0;
        BigDecimal effectiveTotalCost = usingEstimatedOnly ? estTotal : actualRecordedCost;

        BigDecimal profitOrLoss = revenue.subtract(effectiveTotalCost).setScale(2, RoundingMode.HALF_UP);
        BigDecimal estimatedProfit = revenue.subtract(estTotal).setScale(2, RoundingMode.HALF_UP);

        double marginPct = revenue.compareTo(BigDecimal.ZERO) > 0
                ? FleetMetricsHelper.round2((profitOrLoss.doubleValue() / revenue.doubleValue()) * 100.0)
                : 0.0;

        BigDecimal distBd = BigDecimal.valueOf(distance);
        BigDecimal costPerKm = distance > 0 ? effectiveTotalCost.divide(distBd, 2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        BigDecimal revPerKm = distance > 0 ? revenue.divide(distBd, 2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        BigDecimal profitPerKm = distance > 0 ? profitOrLoss.divide(distBd, 2, RoundingMode.HALF_UP) : BigDecimal.ZERO;

        double co2Kg = trip.getEstimatedCo2Kg() != null ? trip.getEstimatedCo2Kg()
                : (fallbackEst != null ? fallbackEst.estimatedCo2Kg() : 0.0);

        LocalDateTime tripDate = trip.getCompletionTime() != null ? trip.getCompletionTime()
                : (trip.getDispatchTime() != null ? trip.getDispatchTime() : trip.getCreatedAt());

        return new TripProfitabilityDto(
                trip.getTripId(),
                trip.getSource() + " -> " + trip.getDestination(),
                trip.getSource(),
                trip.getDestination(),
                trip.getStatus().name(),
                v != null ? v.getVehicleId() : null,
                v != null ? v.getRegistrationNumber() : "—",
                v != null ? v.getVehicleName() : "—",
                d != null ? d.getDriverId() : null,
                d != null ? d.getName() : "—",
                FleetMetricsHelper.round2(distance),
                revenue.setScale(2, RoundingMode.HALF_UP),
                actualFuelCost.setScale(2, RoundingMode.HALF_UP),
                actualToll.setScale(2, RoundingMode.HALF_UP),
                actualDriver.setScale(2, RoundingMode.HALF_UP),
                actualOther.setScale(2, RoundingMode.HALF_UP),
                actualRecordedCost,
                estFuel.setScale(2, RoundingMode.HALF_UP),
                estToll.setScale(2, RoundingMode.HALF_UP),
                estDriver.setScale(2, RoundingMode.HALF_UP),
                estOther.setScale(2, RoundingMode.HALF_UP),
                estTotal.setScale(2, RoundingMode.HALF_UP),
                effectiveTotalCost,
                usingEstimatedOnly,
                profitOrLoss,
                estimatedProfit,
                marginPct,
                costPerKm,
                revPerKm,
                profitPerKm,
                FleetMetricsHelper.round2(co2Kg),
                tripDate
        );
    }

    private BigDecimal sumExpensesByTypes(List<Expense> expenses, Set<ExpenseType> types) {
        return expenses.stream()
                .filter(e -> types.contains(e.getExpenseType()))
                .map(e -> e.getAmount() != null ? e.getAmount() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private List<RouteProfitabilityDto> aggregateRoutes(List<TripProfitabilityDto> trips) {
        Map<String, List<TripProfitabilityDto>> byRoute = trips.stream()
                .collect(Collectors.groupingBy(TripProfitabilityDto::route));

        List<RouteProfitabilityDto> list = new ArrayList<>();
        for (var entry : byRoute.entrySet()) {
            List<TripProfitabilityDto> group = entry.getValue();
            double totalDist = group.stream().mapToDouble(TripProfitabilityDto::distanceKm).sum();
            BigDecimal rev = group.stream().map(TripProfitabilityDto::revenue).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal cost = group.stream().map(TripProfitabilityDto::effectiveTotalCost).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal profit = rev.subtract(cost).setScale(2, RoundingMode.HALF_UP);
            double avgMargin = rev.compareTo(BigDecimal.ZERO) > 0
                    ? FleetMetricsHelper.round2((profit.doubleValue() / rev.doubleValue()) * 100.0)
                    : 0.0;
            BigDecimal ppk = totalDist > 0
                    ? profit.divide(BigDecimal.valueOf(totalDist), 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            list.add(new RouteProfitabilityDto(
                    entry.getKey(),
                    group.size(),
                    FleetMetricsHelper.round2(totalDist),
                    rev.setScale(2, RoundingMode.HALF_UP),
                    cost.setScale(2, RoundingMode.HALF_UP),
                    profit,
                    avgMargin,
                    ppk
            ));
        }
        return list;
    }

    private List<VehicleProfitabilityDto> aggregateVehicles(
            List<TripProfitabilityDto> trips,
            List<MaintenanceLog> maintLogs,
            Long vehicleIdFilter
    ) {
        List<Vehicle> vehicles = vehicleIdFilter != null
                ? vehicleRepository.findById(vehicleIdFilter).map(List::of).orElse(List.of())
                : vehicleRepository.findAll();

        Map<Long, List<TripProfitabilityDto>> tripsByVeh = trips.stream()
                .filter(t -> t.vehicleId() != null)
                .collect(Collectors.groupingBy(TripProfitabilityDto::vehicleId));

        Map<Long, BigDecimal> maintByVeh = maintLogs.stream()
                .filter(m -> m.getVehicle() != null)
                .collect(Collectors.groupingBy(
                        m -> m.getVehicle().getVehicleId(),
                        Collectors.reducing(BigDecimal.ZERO, m -> m.getCost() != null ? m.getCost() : BigDecimal.ZERO, BigDecimal::add)
                ));

        List<VehicleProfitabilityDto> result = new ArrayList<>();
        for (Vehicle v : vehicles) {
            List<TripProfitabilityDto> vt = tripsByVeh.getOrDefault(v.getVehicleId(), List.of());
            double dist = vt.stream().mapToDouble(TripProfitabilityDto::distanceKm).sum();
            BigDecimal rev = vt.stream().map(TripProfitabilityDto::revenue).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal opCost = vt.stream().map(TripProfitabilityDto::effectiveTotalCost).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal maintCost = maintByVeh.getOrDefault(v.getVehicleId(), BigDecimal.ZERO);
            BigDecimal netProfit = rev.subtract(opCost).subtract(maintCost).setScale(2, RoundingMode.HALF_UP);
            BigDecimal ppk = dist > 0 ? netProfit.divide(BigDecimal.valueOf(dist), 2, RoundingMode.HALF_UP) : BigDecimal.ZERO;

            FleetMetricsHelper.FuelEfficiencyResult eff = metricsHelper.resolveFuelEfficiency(v, fuelLogRepository.findByVehicle(v));

            result.add(new VehicleProfitabilityDto(
                    v.getVehicleId(),
                    v.getRegistrationNumber(),
                    v.getVehicleName(),
                    v.getVehicleType(),
                    v.getFuelType(),
                    vt.size(),
                    FleetMetricsHelper.round2(dist),
                    rev.setScale(2, RoundingMode.HALF_UP),
                    opCost.setScale(2, RoundingMode.HALF_UP),
                    maintCost.setScale(2, RoundingMode.HALF_UP),
                    netProfit,
                    ppk,
                    eff.kmPerLiter()
            ));
        }
        result.sort(Comparator.comparing(VehicleProfitabilityDto::netProfit).reversed());
        return result;
    }

    private List<TrendPointDto> buildMonthlyTrends(
            List<TripProfitabilityDto> trips,
            List<FuelLog> fuelLogs,
            List<Expense> expenses,
            List<MaintenanceLog> maintLogs
    ) {
        TreeMap<String, TrendAccumulator> map = new TreeMap<>();

        for (TripProfitabilityDto t : trips) {
            if (t.tripDate() == null) continue;
            String key = t.tripDate().format(MONTH_FMT);
            TrendAccumulator acc = map.computeIfAbsent(key, k -> new TrendAccumulator());
            acc.revenue = acc.revenue.add(t.revenue());
            acc.tripCount++;
        }
        for (FuelLog f : fuelLogs) {
            if (f.getFuelDate() == null) continue;
            String key = f.getFuelDate().format(MONTH_FMT);
            TrendAccumulator acc = map.computeIfAbsent(key, k -> new TrendAccumulator());
            acc.fuelCost = acc.fuelCost.add(f.getCost() != null ? f.getCost() : BigDecimal.ZERO);
        }
        for (Expense e : expenses) {
            if (e.getExpenseDate() == null) continue;
            String key = e.getExpenseDate().format(MONTH_FMT);
            TrendAccumulator acc = map.computeIfAbsent(key, k -> new TrendAccumulator());
            acc.otherExpenses = acc.otherExpenses.add(e.getAmount() != null ? e.getAmount() : BigDecimal.ZERO);
        }
        for (MaintenanceLog m : maintLogs) {
            if (m.getStartDate() == null) continue;
            String key = m.getStartDate().format(MONTH_FMT);
            TrendAccumulator acc = map.computeIfAbsent(key, k -> new TrendAccumulator());
            acc.maintCost = acc.maintCost.add(m.getCost() != null ? m.getCost() : BigDecimal.ZERO);
        }

        List<TrendPointDto> points = new ArrayList<>();
        for (var entry : map.entrySet()) {
            TrendAccumulator a = entry.getValue();
            BigDecimal totalCost = a.fuelCost.add(a.otherExpenses).add(a.maintCost).setScale(2, RoundingMode.HALF_UP);
            BigDecimal profit = a.revenue.subtract(totalCost).setScale(2, RoundingMode.HALF_UP);
            points.add(new TrendPointDto(
                    entry.getKey(),
                    a.revenue.setScale(2, RoundingMode.HALF_UP),
                    a.fuelCost.setScale(2, RoundingMode.HALF_UP),
                    a.otherExpenses.setScale(2, RoundingMode.HALF_UP),
                    a.maintCost.setScale(2, RoundingMode.HALF_UP),
                    totalCost,
                    profit,
                    a.tripCount
            ));
        }
        return points;
    }

    private List<Trip> filterTrips(List<Trip> trips, LocalDate startDate, LocalDate endDate, Long vehicleId) {
        return trips.stream()
                .filter(t -> vehicleId == null || (t.getVehicle() != null && vehicleId.equals(t.getVehicle().getVehicleId())))
                .filter(t -> {
                    LocalDateTime dt = t.getCompletionTime() != null ? t.getCompletionTime()
                            : (t.getDispatchTime() != null ? t.getDispatchTime() : t.getCreatedAt());
                    return dt == null || inDateRange(dt.toLocalDate(), startDate, endDate);
                })
                .toList();
    }

    private boolean inDateRange(LocalDate date, LocalDate start, LocalDate end) {
        if (date == null) return true;
        if (start != null && date.isBefore(start)) return false;
        if (end != null && date.isAfter(end)) return false;
        return true;
    }

    private static final class TrendAccumulator {
        BigDecimal revenue = BigDecimal.ZERO;
        BigDecimal fuelCost = BigDecimal.ZERO;
        BigDecimal otherExpenses = BigDecimal.ZERO;
        BigDecimal maintCost = BigDecimal.ZERO;
        int tripCount = 0;
    }
}

