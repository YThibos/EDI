Feature: The captain decides, and EDI carries the answer on
  A choice that is the captain's reaches the captain as a decision: one question with lettered options, about one task.
  The task waits until the question is answered, and the answer stays as the captain gave it.

  Rule: A question waits on the captain until it is answered

    @over-http
    Scenario: A question stays on the captain's list until it is answered
      Given the task "fit-lamp"
      When EDI asks "Which lamp?" about "fit-lamp"
      Then the captain's list holds "Which lamp?"
      And "fit-lamp" waits for an answer
      When the captain answers "Which lamp?" with option A
      Then the captain's list is empty
      And "fit-lamp" no longer waits

    Scenario: An open question is still on the captain's list after EDI restarts
      Given the task "fit-lamp"
      And EDI asks "Which lamp?" about "fit-lamp"
      When EDI restarts
      Then the captain's list holds "Which lamp?"
      When the captain answers "Which lamp?" with option A
      Then the captain's list is empty

    Scenario: A question asked again stays one question under its first number
      Given the task "fit-lamp"
      And EDI asks "Which lamp?" about "fit-lamp"
      When EDI asks "Which lamp?" about "fit-lamp"
      Then "Which lamp?" is D1
      And the captain's list holds "Which lamp?"

    Scenario: Two questions about one task are answered one by one
      Given the task "fit-lamp"
      And EDI asks "Which ladder?" about "fit-lamp"
      And EDI asks "Which lamp?" about "fit-lamp"
      When the captain tries to answer the question about "fit-lamp" with option A
      Then EDI refuses with "fit-lamp waits on D1 and D2; name one of them by its number."
      When the captain answers "Which ladder?" with option A
      Then the captain's list holds "Which lamp?"
      And "fit-lamp" waits for an answer

    Scenario: A task is not dropped while a question about it is open
      Given the task "fit-lamp"
      And EDI asks "Which lamp?" about "fit-lamp"
      When EDI tries to drop "fit-lamp" on the captain's words "Drop the lamp."
      Then EDI refuses with "fit-lamp waits on D1; it is dropped once that decision is answered."
      And the captain's list holds "Which lamp?"

    Scenario: A question asked before an update of EDI is still answered after it
      Given a version of EDI that kept one question per task asked "Which lamp?" about "fit-lamp"
      When EDI is updated
      Then the captain's list holds "Which lamp?"
      When EDI asks "Which ladder?" about "fit-lamp"
      And the captain answers "Which lamp?" with option A
      Then the captain's list holds "Which ladder?"

  Rule: An answer stays as the captain gave it

    @over-http
    Scenario: The captain answers in words of their own and chooses no option
      Given the task "fit-lamp"
      And EDI asks "Which lamp?" about "fit-lamp"
      When the captain answers "Which lamp?" in these words:
        """
        Neither, keep the "old" lamp
        until spring
        """
      Then the captain's list is empty
      And the answer to "Which lamp?" chooses no option and reads:
        """
        Neither, keep the "old" lamp
        until spring
        """

    Scenario: An answered question is not answered a second time
      Given the task "fit-lamp"
      And EDI asks "Which lamp?" about "fit-lamp"
      And the captain answers "Which lamp?" with option A
      When the captain tries to answer "Which lamp?" with option B
      Then EDI refuses with "D1 is already answered"
      And the answer to "Which lamp?" chooses option A

    Scenario: An option the question no longer offers is refused
      Given the task "fit-lamp"
      And EDI asks "Which lamp?" about "fit-lamp" with the options:
        | A | LED |
        | B | Oil |
        | C | Gas |
      And EDI asks "Which lamp?" about "fit-lamp" with the options:
        | A | LED |
        | B | Oil |
      When the captain tries to answer "Which lamp?" with option C
      Then EDI refuses with "D1 offers no option C."
      And the captain's list holds "Which lamp?"

  Rule: The answer reaches whoever waits for it

    Scenario: The answer settles the question of the worker that asked
      Given a worker on the task "fit-lamp"
      And the worker asks "Brass or oil?" under the key "lamp-choice"
      And EDI asks "Brass or oil?" about "fit-lamp" with the options:
        | A | Brass |
        | B | Oil   |
      When the captain answers "Brass or oil?" with option B
      Then the worker is told:
        """
        Answer to D1 Brass or oil?
        Chosen: option B, Oil
        The captain's words: "B"
        """
      And the worker no longer waits on a question once it has read its message

    Scenario: An answer leaves a question the worker asked later open
      Given a worker on the task "fit-lamp"
      And the worker asks "Brass or oil?" under the key "lamp-choice"
      And EDI asks "Brass or oil?" about "fit-lamp"
      And the worker asks "May the wiring stay?" under the key "wiring"
      When the captain answers "Brass or oil?" with option B
      Then the worker still waits on "wiring" once it has read its message

  Rule: The answer about a task's ticket holds, whatever the tracker does

    Scenario: An answer given while the tracker cannot be reached books the ticket later
      Given EDI asks which ticket the task "fit-lamp" books on
      And the tracker cannot be reached for the next ticket
      When the captain answers that "fit-lamp" gets a new ticket
      Then the captain's list is empty
      And "fit-lamp" has no ticket
      When EDI turns to the answered tickets again
      Then "fit-lamp" has a ticket

    Scenario: A ticket the tracker cannot make holds up no other
      Given EDI asks which ticket the task "fit-lamp" books on
      And EDI asks which ticket the task "hang-bell" books on
      And the tracker cannot be reached for the next ticket
      And the captain answers that "fit-lamp" gets a new ticket
      And the tracker cannot be reached for the next ticket
      And the captain answers that "hang-bell" gets a new ticket
      And the tracker cannot be reached for the next ticket
      When EDI turns to the answered tickets again
      Then "fit-lamp" has no ticket
      And "hang-bell" has a ticket
