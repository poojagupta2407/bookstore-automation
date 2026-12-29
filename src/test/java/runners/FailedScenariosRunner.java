package runners;

import io.cucumber.testng.AbstractTestNGCucumberTests;
import io.cucumber.testng.CucumberOptions;

/**
 * Re-runs ONLY the scenarios listed in target/rerun/failed_scenarios.txt
 * (written by TestRunner's rerun plugin). Used by the Jenkins "Rerun failed"
 * stage - never by the normal run (testng.xml doesn't include it).
 */
@CucumberOptions(
        features = "@target/rerun/failed_scenarios.txt",
        glue = {"stepDefinitions", "hooks"},
        plugin = {
                "pretty",
                "summary",
                "html:target/cucumber-reports/cucumber-rerun.html",
                "json:target/cucumber-reports/cucumber-rerun.json",
                "io.qameta.allure.cucumber7jvm.AllureCucumber7Jvm"      // NEW: write Allure results
        },
        monochrome = true
)
public class FailedScenariosRunner extends AbstractTestNGCucumberTests {
}
