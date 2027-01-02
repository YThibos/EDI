Feature: A scenario that does not hold

  Scenario: A question nobody asked waits on the captain
    Given the task "fit-lamp"
    Then the captain's list holds "Which lamp?"
