Feature: Urgent work is built on the model for urgent work
  An urgent item harms work until it is done, so the dispatch rules name the model it is built on, whatever its size.
  A smaller model builds it only when the captain says so for that one task.

  Rule: An urgent item is built on the model the rules name for urgent work

    Scenario: A defect that becomes urgent moves to the model for urgent work
      Given the defect "fit-lamp"
      Then EDI would build "fit-lamp" on "claude-sonnet-5-5 at high"
      When the item of "fit-lamp" becomes urgent
      Then EDI would build "fit-lamp" on "claude-opus-5-5 at high, chosen by the rule for urgent work on bugfix"

    Scenario: A defect whose priority cannot be read waits until it can
      Given the defect "fit-lamp"
      And the repository does not answer
      When EDI is asked to build "fit-lamp"
      Then EDI refuses with "The priority of fit-lamp's item could not be read"
      When the repository answers again
      Then EDI would build "fit-lamp" on "claude-sonnet-5-5 at high"

  Rule: A smaller model builds an urgent item only on the captain's word for that task

    Scenario: An urgent defect is not built on a smaller model without the captain's word
      Given the defect "fit-lamp"
      And the item of "fit-lamp" becomes urgent
      When EDI is asked to build "fit-lamp" on the smaller model
      Then EDI refuses with "fit-lamp's item is urgent, and the captain's override runs it on claude-sonnet-5-5 at high, below claude-opus-5-5 at high"

    Scenario: The captain's word for a smaller model still holds after EDI restarts
      Given the defect "fit-lamp"
      And the item of "fit-lamp" becomes urgent
      And the captain says "Sonnet will do for the lamp." to build "fit-lamp" on a smaller model
      When EDI restarts
      Then EDI would build "fit-lamp" on the smaller model on the captain's word "Sonnet will do for the lamp."

    Scenario: The captain's word for one urgent defect does not cover another
      Given the defect "fit-lamp"
      And the defect "hang-bell"
      And the item of "fit-lamp" becomes urgent
      And the item of "hang-bell" becomes urgent
      And the captain says "Sonnet will do for the lamp." to build "fit-lamp" on a smaller model
      When EDI is asked to build "hang-bell" on the smaller model
      Then EDI refuses with "hang-bell's item is urgent"

  Rule: A worker whose item becomes urgent works on, and the primary is told once

    Scenario: The primary is told once of a worker on a smaller model, also after EDI restarts
      Given a worker that builds the defect "fit-lamp" on the smaller model
      When the item of "fit-lamp" becomes urgent
      And EDI looks for urgent work on a smaller model
      And EDI looks for urgent work on a smaller model
      And EDI restarts
      And EDI looks for urgent work on a smaller model
      Then the primary was told once that "fit-lamp" runs on "claude-sonnet-5-5 at high, below claude-opus-5-5 at high"
      And the worker on "fit-lamp" still works
