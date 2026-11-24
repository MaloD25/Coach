
package com.malo.coach.calendar;

import java.security.Principal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clubs/me/calendar")
public class CareerSeasonReportController {

    private final CareerSeasonReportService reports;

    public CareerSeasonReportController(
            CareerSeasonReportService reports) {

        this.reports = reports;
    }

    @GetMapping("/season/report")
    public CareerSeasonReportService.Report currentReport(
            Principal principal) {

        return reports.getCurrentReport(
                principal.getName());
    }

    @GetMapping("/seasons/{seasonId}/report")
    public CareerSeasonReportService.Report historicalReport(
            @PathVariable long seasonId,
            Principal principal) {

        return reports.getReport(
                principal.getName(),
                seasonId);
    }
}
