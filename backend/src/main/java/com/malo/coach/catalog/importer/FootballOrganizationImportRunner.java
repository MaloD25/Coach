
package com.malo.coach.catalog.importer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        name = "coach.catalog.organizations-import.enabled",
        havingValue = "true"
)
public class FootballOrganizationImportRunner
        implements ApplicationRunner {

    private static final Logger logger =
            LoggerFactory.getLogger(
                    FootballOrganizationImportRunner.class
            );

    private final FootballOrganizationImportService importService;

    public FootballOrganizationImportRunner(
            FootballOrganizationImportService importService) {
        this.importService = importService;
    }

    @Override
    public void run(ApplicationArguments args) {
        var result = importService.importPilot();

        logger.info(
                "Import organisations : {} championnats créés, "
                        + "{} actualisés, {} clubs créés, "
                        + "{} actualisés.",
                result.leaguesCreated(),
                result.leaguesUpdated(),
                result.clubsCreated(),
                result.clubsUpdated()
        );
    }
}
