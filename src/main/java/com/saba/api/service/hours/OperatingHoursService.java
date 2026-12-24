package com.saba.api.service.hours;

import com.saba.api.audit.AuditContextSetter;
import com.saba.api.domain.entity.Restaurant;
import com.saba.api.domain.entity.RestaurantCalendarException;
import com.saba.api.domain.entity.RestaurantOperatingHours;
import com.saba.api.dto.request.CalendarExceptionRequest;
import com.saba.api.dto.request.OperatingHoursIntervalRequest;
import com.saba.api.dto.request.UpdateOperatingHoursRequest;
import com.saba.api.dto.response.CalendarExceptionResponse;
import com.saba.api.dto.response.OperatingHoursIntervalResponse;
import com.saba.api.dto.response.RestaurantHoursResponse;
import com.saba.api.exception.ApiErrorCode;
import com.saba.api.exception.CalendarExceptionExistsException;
import com.saba.api.exception.InvalidOperatingHoursException;
import com.saba.api.exception.ResourceNotFoundException;
import com.saba.api.exception.RestaurantClosedException;
import com.saba.api.repository.RestaurantCalendarExceptionRepository;
import com.saba.api.repository.RestaurantOperatingHoursRepository;
import com.saba.api.repository.RestaurantRepository;
import com.saba.api.security.RestaurantRoleAuthorizer;
import com.saba.api.security.StaffRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OperatingHoursService {

    private static final int UPCOMING_EXCEPTION_DAYS = 30;

    private final RestaurantRepository restaurantRepository;
    private final RestaurantOperatingHoursRepository hoursRepository;
    private final RestaurantCalendarExceptionRepository exceptionRepository;
    private final OperatingHoursCalculator calculator;
    private final Clock clock;
    private final RestaurantRoleAuthorizer roleAuthorizer;
    private final AuditContextSetter auditContextSetter;

    public OperatingHoursService(
            RestaurantRepository restaurantRepository,
            RestaurantOperatingHoursRepository hoursRepository,
            RestaurantCalendarExceptionRepository exceptionRepository,
            Clock clock,
            RestaurantRoleAuthorizer roleAuthorizer,
            AuditContextSetter auditContextSetter
    ) {
        this.restaurantRepository = restaurantRepository;
        this.hoursRepository = hoursRepository;
        this.exceptionRepository = exceptionRepository;
        this.calculator = new OperatingHoursCalculator();
        this.clock = clock;
        this.roleAuthorizer = roleAuthorizer;
        this.auditContextSetter = auditContextSetter;
    }

    @Transactional(readOnly = true)
    public RestaurantHoursResponse getHours(UUID restaurantId) {
        Restaurant restaurant = requireActiveRestaurant(restaurantId, false);
        ZoneId zoneId = zoneId(restaurant);
        LocalDateTime localNow = LocalDateTime.ofInstant(clock.instant(), zoneId);
        LocalDate today = localNow.toLocalDate();
        List<RestaurantOperatingHours> weeklyRows = hoursRepository
                .findByRestaurantIdOrderByDayOfWeekAscOpenTimeAsc(restaurantId);
        List<RestaurantCalendarException> exceptions = exceptionRepository
                .findByRestaurantIdAndExceptionDateBetweenOrderByExceptionDateAsc(
                        restaurantId,
                        today.minusDays(1),
                        today.plusDays(UPCOMING_EXCEPTION_DAYS)
                );
        var openingStatus = calculator.evaluate(localNow, toWeeklyIntervals(weeklyRows), toExceptionMap(exceptions));

        return new RestaurantHoursResponse(
                restaurantId,
                zoneId.getId(),
                !weeklyRows.isEmpty(),
                openingStatus.openNow(),
                weeklyRows.isEmpty()
                        && !openingStatus.openNow()
                        && exceptions.stream().noneMatch(exception -> exception.getExceptionDate().equals(today))
                        ? "Closed today — Hours not configured"
                        : openingStatus.message(),
                weeklyRows.stream().map(this::toWeeklyResponse).toList(),
                exceptions.stream()
                        .filter(exception -> !exception.getExceptionDate().isBefore(today))
                        .map(this::toExceptionResponse)
                        .toList()
        );
    }

    @Transactional
    public List<OperatingHoursIntervalResponse> replaceWeeklyHours(
            UUID restaurantId,
            UpdateOperatingHoursRequest request
    ) {
        String actorId = roleAuthorizer.require(restaurantId, StaffRole.MANAGER);
        auditContextSetter.setActor("STAFF", actorId, null);
        Restaurant restaurant = requireActiveRestaurant(restaurantId, true);
        validateWeeklyHours(request.weeklyHours());
        if (request.timezone() != null) {
            restaurant.setTimezone(request.timezone().trim());
            zoneId(restaurant);
        }

        hoursRepository.deleteByRestaurantId(restaurantId);
        List<RestaurantOperatingHours> rows = request.weeklyHours().stream()
                .map(interval -> new RestaurantOperatingHours(
                        restaurantId,
                        interval.dayOfWeek(),
                        interval.isClosed(),
                        interval.isClosed() ? null : interval.openTime(),
                        interval.isClosed() ? null : interval.closeTime()
                ))
                .toList();
        restaurantRepository.saveAndFlush(restaurant);
        return hoursRepository.saveAllAndFlush(rows).stream().map(this::toWeeklyResponse).toList();
    }

    @Transactional
    public CalendarExceptionResponse addException(UUID restaurantId, CalendarExceptionRequest request) {
        String actorId = roleAuthorizer.require(restaurantId, StaffRole.MANAGER);
        auditContextSetter.setActor("STAFF", actorId, null);
        Restaurant restaurant = requireActiveRestaurant(restaurantId, true);
        validateException(request);
        LocalDate localToday = LocalDate.now(clock.withZone(zoneId(restaurant)));
        if (request.exceptionDate().isBefore(localToday)) {
            throw new InvalidOperatingHoursException("Calendar exceptions cannot be created for past dates.");
        }
        if (exceptionRepository.findByRestaurantIdAndExceptionDate(restaurantId, request.exceptionDate()).isPresent()) {
            throw new CalendarExceptionExistsException();
        }

        RestaurantCalendarException exception = exceptionRepository.saveAndFlush(new RestaurantCalendarException(
                restaurantId,
                request.exceptionDate(),
                request.isClosed(),
                request.isClosed() ? null : request.openTime(),
                request.isClosed() ? null : request.closeTime(),
                normalize(request.reason())
        ));
        return toExceptionResponse(exception);
    }

    @Transactional
    public void deleteException(UUID restaurantId, LocalDate exceptionDate) {
        String actorId = roleAuthorizer.require(restaurantId, StaffRole.MANAGER);
        auditContextSetter.setActor("STAFF", actorId, null);
        requireActiveRestaurant(restaurantId, true);
        if (exceptionRepository.findByRestaurantIdAndExceptionDate(restaurantId, exceptionDate).isEmpty()) {
            throw new ResourceNotFoundException(
                    ApiErrorCode.CALENDAR_EXCEPTION_NOT_FOUND.name(),
                    "Calendar exception was not found."
            );
        }
        exceptionRepository.deleteByRestaurantIdAndExceptionDate(restaurantId, exceptionDate);
    }

    @Transactional(readOnly = true)
    public void assertRestaurantOpen(UUID restaurantId) {
        Restaurant restaurant = requireActiveRestaurant(restaurantId, false);
        ZoneId zoneId = zoneId(restaurant);
        LocalDateTime localNow = LocalDateTime.ofInstant(clock.instant(), zoneId);
        LocalDate today = localNow.toLocalDate();
        List<RestaurantOperatingHours> weeklyRows = hoursRepository
                .findByRestaurantIdOrderByDayOfWeekAscOpenTimeAsc(restaurantId);
        List<RestaurantCalendarException> exceptions = exceptionRepository
                .findByRestaurantIdAndExceptionDateBetweenOrderByExceptionDateAsc(
                        restaurantId,
                        today.minusDays(1),
                        today
                );
        var openingStatus = calculator.evaluate(localNow, toWeeklyIntervals(weeklyRows), toExceptionMap(exceptions));
        if (!openingStatus.openNow()) {
            String message = weeklyRows.isEmpty() && exceptions.isEmpty()
                    ? "Ordering is closed because restaurant hours are not configured."
                    : openingStatus.message();
            throw new RestaurantClosedException(message);
        }
    }

    private Restaurant requireActiveRestaurant(UUID restaurantId, boolean forUpdate) {
        var restaurant = forUpdate
                ? restaurantRepository.findByIdForUpdate(restaurantId)
                : restaurantRepository.findById(restaurantId);
        return restaurant.filter(Restaurant::isActive)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.RESTAURANT_NOT_FOUND.name(),
                        "Restaurant was not found."
                ));
    }

    private ZoneId zoneId(Restaurant restaurant) {
        try {
            return ZoneId.of(restaurant.getTimezone());
        } catch (DateTimeException exception) {
            throw new InvalidOperatingHoursException("Restaurant timezone must be a valid IANA timezone.");
        }
    }

    private void validateWeeklyHours(List<OperatingHoursIntervalRequest> intervals) {
        if (intervals.isEmpty()) {
            return;
        }
        Map<DayOfWeek, List<OperatingHoursIntervalRequest>> byDay = new EnumMap<>(DayOfWeek.class);
        for (OperatingHoursIntervalRequest interval : intervals) {
            byDay.computeIfAbsent(interval.dayOfWeek(), ignored -> new ArrayList<>()).add(interval);
        }
        if (byDay.size() != DayOfWeek.values().length) {
            throw new InvalidOperatingHoursException("Provide an entry for every day of the week.");
        }

        for (DayOfWeek day : DayOfWeek.values()) {
            List<OperatingHoursIntervalRequest> dayIntervals = byDay.get(day);
            if (dayIntervals == null || dayIntervals.isEmpty()) {
                throw new InvalidOperatingHoursException("Provide an entry for every day of the week.");
            }
            long closedEntries = dayIntervals.stream().filter(OperatingHoursIntervalRequest::isClosed).count();
            if (closedEntries > 0) {
                if (closedEntries != 1 || dayIntervals.size() != 1
                        || dayIntervals.getFirst().openTime() != null || dayIntervals.getFirst().closeTime() != null) {
                    throw new InvalidOperatingHoursException("A closed day must have exactly one entry and no times.");
                }
                continue;
            }
            for (OperatingHoursIntervalRequest interval : dayIntervals) {
                if (interval.openTime() == null || interval.closeTime() == null
                        || interval.openTime().equals(interval.closeTime())) {
                    throw new InvalidOperatingHoursException("Open intervals require different open and close times.");
                }
            }
        }
        validateNoWeeklyOverlap(byDay);
    }

    private void validateNoWeeklyOverlap(Map<DayOfWeek, List<OperatingHoursIntervalRequest>> byDay) {
        Map<DayOfWeek, List<MinuteInterval>> segmentsByDay = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek day : DayOfWeek.values()) {
            segmentsByDay.put(day, new ArrayList<>());
        }
        for (Map.Entry<DayOfWeek, List<OperatingHoursIntervalRequest>> entry : byDay.entrySet()) {
            for (OperatingHoursIntervalRequest interval : entry.getValue()) {
                if (interval.isClosed()) {
                    continue;
                }
                int start = interval.openTime().toSecondOfDay();
                int end = interval.closeTime().toSecondOfDay();
                if (end > start) {
                    segmentsByDay.get(entry.getKey()).add(new MinuteInterval(start, end));
                } else {
                    segmentsByDay.get(entry.getKey()).add(new MinuteInterval(start, 86_400));
                    segmentsByDay.get(entry.getKey().plus(1)).add(new MinuteInterval(0, end));
                }
            }
        }
        for (List<MinuteInterval> segments : segmentsByDay.values()) {
            segments.sort(Comparator.comparingInt(MinuteInterval::start));
            for (int index = 1; index < segments.size(); index++) {
                if (segments.get(index).start() < segments.get(index - 1).end()) {
                    throw new InvalidOperatingHoursException("Operating intervals must not overlap.");
                }
            }
        }
    }

    private void validateException(CalendarExceptionRequest request) {
        if (request.isClosed()) {
            if (request.openTime() != null || request.closeTime() != null) {
                throw new InvalidOperatingHoursException("Closed-date exceptions must not include hours.");
            }
        } else if (request.openTime() == null || request.closeTime() == null
                || request.openTime().equals(request.closeTime())) {
            throw new InvalidOperatingHoursException("Special hours require different open and close times.");
        }
    }

    private Map<DayOfWeek, List<OperatingHoursCalculator.TimeInterval>> toWeeklyIntervals(
            List<RestaurantOperatingHours> rows
    ) {
        Map<DayOfWeek, List<OperatingHoursCalculator.TimeInterval>> weekly = new EnumMap<>(DayOfWeek.class);
        for (RestaurantOperatingHours row : rows) {
            if (!row.isClosed()) {
                weekly.computeIfAbsent(row.getDayOfWeek(), ignored -> new ArrayList<>())
                        .add(new OperatingHoursCalculator.TimeInterval(row.getOpenTime(), row.getCloseTime()));
            }
        }
        return weekly;
    }

    private Map<LocalDate, OperatingHoursCalculator.CalendarOverride> toExceptionMap(
            List<RestaurantCalendarException> rows
    ) {
        Map<LocalDate, OperatingHoursCalculator.CalendarOverride> exceptions = new HashMap<>();
        for (RestaurantCalendarException row : rows) {
            exceptions.put(row.getExceptionDate(), new OperatingHoursCalculator.CalendarOverride(
                    row.isClosed(), row.getOpenTime(), row.getCloseTime(), row.getReason()
            ));
        }
        return exceptions;
    }

    private OperatingHoursIntervalResponse toWeeklyResponse(RestaurantOperatingHours row) {
        return new OperatingHoursIntervalResponse(
                row.getDayOfWeek(), row.isClosed(), row.getOpenTime(), row.getCloseTime()
        );
    }

    private CalendarExceptionResponse toExceptionResponse(RestaurantCalendarException exception) {
        return new CalendarExceptionResponse(
                exception.getId(),
                exception.getExceptionDate(),
                exception.isClosed(),
                exception.getOpenTime(),
                exception.getCloseTime(),
                exception.getReason()
        );
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private record MinuteInterval(int start, int end) {
    }
}
