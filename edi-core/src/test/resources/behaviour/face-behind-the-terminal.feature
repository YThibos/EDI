Feature: The face behind the terminal shows EDI speaking
  While EDI reads a reply aloud, the face behind the terminal shows EDI speaking.
  The face shows how the fleet stands again as soon as the voice stops.

  Background:
    Given a picture of EDI speaking

  Scenario: The face speaks for as long as a reply is read aloud
    When EDI starts to read a reply aloud
    Then the face shows EDI speaking
    When the reply has been read to its end
    Then the face shows that all is quiet

  Scenario: The face speaks again for a second reply
    Given EDI is reading a reply aloud
    When the reply has been read to its end
    Then the face shows that all is quiet
    When EDI starts to read a reply aloud
    Then the face shows EDI speaking

  Scenario: The face stops speaking when the reading breaks off
    Given EDI is reading a reply aloud
    When the reading breaks off
    Then the face shows that all is quiet

  Scenario: A question that waits is shown again as soon as the reading ends
    Given the task "fit-lamp"
    And EDI asks "Which lamp?" about "fit-lamp"
    When EDI starts to read a reply aloud
    Then the face shows EDI speaking
    When the reply has been read to its end
    Then the face shows that a question waits

  Scenario: A question asked while a reply is read aloud is shown once the reading ends
    Given the task "fit-lamp"
    And EDI is reading a reply aloud
    When EDI asks "Which lamp?" about "fit-lamp"
    Then the face still shows EDI speaking
    When the reply has been read to its end
    Then the face shows that a question waits

  Scenario: The face stays as it is when the picture of EDI speaking is gone
    Given the task "fit-lamp"
    And EDI asks "Which lamp?" about "fit-lamp"
    And the picture of EDI speaking is gone
    When EDI starts to read a reply aloud
    Then the face shows that a question waits

  Scenario: The face falls quiet when EDI stops in the middle of a reply
    Given EDI is reading a reply aloud
    When EDI stops
    Then the face shows that all is quiet
