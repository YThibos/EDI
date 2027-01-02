Feature: EDI reads aloud the replies the captain chose
  Every reply is of a kind: an answer to what the captain typed, or to news that reached EDI while it worked.
  The captain chooses the kinds read aloud, and hears them while present.

  Background:
    Given speech is on

  Rule: Without a choice, only the replies to the captain are read aloud

    Scenario: The captain hears the reply to a typed message and not the reply to a worker's news
      When the captain types "How is the lamp?"
      And EDI replies "The lamp burns bright."
      And news arrives that a worker is done
      And EDI replies "The bell hangs."
      Then the captain hears:
        | The lamp burns bright. |
      And EDI says the last other reply was "a worker is done - not read aloud, that kind was switched off"

    Scenario: A reply to the captain stays one when news arrives while EDI writes it
      When the captain types "How is the lamp?"
      And news arrives that a worker needs the captain
      And EDI replies "The lamp burns bright."
      Then the captain hears:
        | The lamp burns bright. |

    Scenario: A question the captain answers in a dialog makes the reply one to the captain
      When news arrives that a worker needs the captain
      And the captain answers "Brass" to "Brass or oil?" in a dialog
      And EDI replies "Brass it is."
      Then the captain hears:
        | Brass it is. |

  Rule: The captain chooses the kinds read aloud

    Scenario: The captain hears the replies of the kinds chosen and no other
      Given the captain chose to hear "worker-needs-you"
      When news arrives that a worker needs the captain
      And EDI replies "The ladder is short."
      And news arrives that a worker is done
      And EDI replies "The bell hangs."
      And the captain types "How is the lamp?"
      And EDI replies "The lamp burns bright."
      Then the captain hears:
        | The ladder is short. |

    Scenario: News that arrives a second time while EDI writes counts as the more pressing of the two
      Given the captain chose to hear "worker-needs-you"
      When news arrives that a worker needs the captain
      And news arrives that a worker is done
      And EDI replies "The ladder is short."
      Then the captain hears:
        | The ladder is short. |

    Scenario: A kind chosen while EDI writes holds for that reply
      When news arrives that a worker is done
      And the captain chose to hear "typed, worker-done"
      And EDI replies "The bell hangs."
      Then the captain hears:
        | The bell hangs. |

    Scenario: A reply keeps its kind when EDI restarts while it is written
      Given the captain chose to hear "worker-done"
      When news arrives that a worker is done
      And EDI restarts
      And EDI replies "The bell hangs."
      Then the captain hears:
        | The bell hangs. |

    Scenario: A reply to the captain is still read aloud when EDI is updated while it is written
      Given the captain typed a message to a version of EDI that knew no kinds of reply
      When EDI is updated to one that does
      And EDI replies "The lamp burns bright."
      Then the captain hears:
        | The lamp burns bright. |

  Rule: News never cuts the reply being read

    Scenario: The reply to news that is ready while another is read stays silent, and EDI says why
      Given the captain chose to hear "typed, worker-done"
      When the captain types "How is the lamp?"
      And EDI replies "The lamp burns bright."
      And news arrives that a worker is done
      And EDI replies "The bell hangs." while the last reply is still read
      Then the captain hears:
        | The lamp burns bright. |
      And EDI says the last other reply was "a worker is done - not read aloud, another reply was being read"

    Scenario: The captain types a message and the reply being read stops
      Given the captain chose to hear "typed, worker-done"
      When news arrives that a worker is done
      And EDI replies "The bell hangs."
      And the captain types "How is the lamp?"
      Then the reading stops
