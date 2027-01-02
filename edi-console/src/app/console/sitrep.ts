export interface Sitrep {
  schema: 'edi-sitrep.v1';
  generated: string;
  zone: string;
  machine: string;
  address: string;
  presence: PresenceShown;
  speech: SpeechShown;
  usageLimit: LimitStop | null;
  decisions: DecisionCard[];
  boards: WaitingBoard[];
  reviews: ReadyForReview[];
  mergedDeliveries: MergedDelivery[];
  tickets: Ticket[];
  quietTickets: Ticket[];
  asks: Ask[];
  asksPutOff: Ask[];
  checkedForYouTotal: number;
  update: UpdateLine | null;
  workerQuestions: WorkerQuestion[];
  atWork: OngoingTask[];
  plansAtWork: OngoingPlan[];
  waitingOnOthers: OutsideWait[];
  standingStill: StandingStill[];
  plansStandingStill: OngoingPlan[];
  researchDone: ResearchDone[];
  landed: LandedTask[];
  landedTotal: number;
  charted: ChartedTask[];
  chartedTotal: number;
  links?: Record<string, TaskLinks>;
}

export interface UpdateLine {
  headline: string;
  titles: string[];
}

export interface TaskLinks {
  key: string | null;
  tracker: string | null;
  request: { url: string; number: number; state: string; step: string | null } | null;
  branch: { name: string; url: string | null } | null;
  board: string | null;
  report: string | null;
  decisions: string[];
  filesAsLanded: string | null;
}

export interface PresenceShown {
  mode: 'present' | 'quiet' | 'away';
  demo: boolean;
  words: string;
}

export type PresenceChoice = 'present' | 'quiet' | 'demo' | 'demo-off';

export interface SpeechShown {
  state: 'off' | 'idle' | 'speaking' | 'error';
  since: string;
  words: string;
}

export interface LimitStop {
  resetsAt: string | null;
  tasks: string[];
}

export interface DecisionCard {
  number: string;
  task: string;
  projects: string[];
  title: string;
  context: string;
  options: DecisionOption[];
  recommended: Recommendation;
  urgent: boolean;
  raisedAt: string;
  stops: string | null;
}

export interface DecisionOption {
  key: string;
  text: string;
}

export interface Recommendation {
  key: string;
  why: string;
}

export interface WaitingBoard {
  number: string;
  task: string;
  title: string;
  projects: string[];
  questions: number;
  link: string;
  decisions: BoardDecision[];
}

export interface BoardDecision {
  number: string;
  title: string;
}

export interface ReadyForReview {
  task: string;
  title: string;
  projects: string[];
  url: string;
  stackedOn?: string | null;
  afterLanding: AfterLanding;
  stoppedOnAnErrorAt: string | null;
}

export interface MergedDelivery {
  call: string;
  task: string;
  title: string;
  projects: string[];
  steps: StepAfterLanding[];
  notes: string[];
  proven: Proof[];
}

export interface Ticket {
  call: string;
  key: string;
  projects: string[];
  slices: TicketSlice[];
  steps: StepAfterLanding[];
}

export interface TicketSlice {
  task: string;
  name: string;
  stillToBeMerged: boolean;
  notes: string[];
  proven: Proof[];
}

export interface Proof {
  pieces: StepPiece[];
}

export type StepKind = 'look' | 'word' | 'check' | 'test' | 'do' | 'unmarked';

export interface StepAfterLanding {
  call: string;
  task: string;
  number: number;
  kind: StepKind;
  reason: string | null;
  text: string;
  checklist: string[];
  pieces: StepPiece[];
  done: boolean;
  check: StepCheck | null;
  factUnreadable: string | null;
  waitsSince: string | null;
}

export type StepCheck =
  | { outcome: 'passed' | 'failed' | 'put-back'; command: string; answer: string; because: null; at: string }
  | { outcome: 'not-checked' | 'met' | 'put-back'; command: null; answer: null; because: string; at: string };

export interface CheckedStep {
  title: string;
  projects: string[];
  step: StepAfterLanding;
}

export type AnswerToAnAsk = 'do-it' | 'myself' | 'not-now';

export interface Ask {
  title: string;
  projects: string[];
  step: StepAfterLanding;
  where: StepPiece[];
  undo: StepPiece[];
  answer: AnswerToAnAsk | null;
  notes: string[];
}

export interface StepPiece {
  kind: 'text' | 'code' | 'link' | 'heading' | 'path';
  text: string;
  href: string | null;
  anchor: string | null;
  address: string | null;
}

export interface AfterLanding {
  steps: string[];
  landingOrder: string | null;
}

export interface WorkerQuestion {
  task: string;
  title: string;
  projects: string[];
  question: string;
  askedAt: string;
}

export type Party = 'captain' | 'worker' | 'outside' | 'nobody';

export interface WaitsOn {
  party: Party;
  name: string | null;
  since: string;
  stale: boolean;
}

export interface OngoingTask {
  task: string;
  key: string | null;
  title: string;
  kind: string;
  projects: string[];
  state: string;
  doing: string;
  draft: string | null;
  comingBack: string | null;
  limitResetsAt: string | null;
  stoppedOnAnErrorAt: string | null;
  waitsOn: WaitsOn;
}

export interface OngoingPlan {
  key: string;
  title: string;
  project: string;
  total: number;
  stages: StageCount[];
  slices: PlanSlice[];
  next: NextSlice | null;
  waitsOn: WaitsOn;
}

export interface StageCount {
  stage: string;
  count: number;
}

export interface PlanSlice {
  number: number;
  task: string;
  title: string;
  stage: string;
  ongoing: boolean;
  comingBack: string | null;
  stoppedOnAnErrorAt: string | null;
}

export interface NextSlice {
  number: number;
  title: string;
  waitsFor: string;
}

export interface StandingStill {
  task: string;
  key: string | null;
  title: string;
  kind: string;
  projects: string[];
  state: string;
  doing: string | null;
  comingBack: string | null;
  note: string | null;
  notLanded: string | null;
  draft: string | null;
  limitResetsAt: string | null;
  stoppedOnAnErrorAt: string | null;
  waitsOn: WaitsOn;
}

export interface OutsideWait {
  task: string;
  key: string | null;
  title: string;
  kind: string;
  projects: string[];
  slice: string | null;
  why: string;
  waitsOn: WaitsOn;
}

export interface ResearchDone {
  task: string;
  key: string | null;
  title: string;
  projects: string[];
  nextStep: string;
  waitsOn: WaitsOn;
}

export interface LandedTask {
  task: string;
  title: string;
  kind: string;
  projects: string[];
  landedAt: string;
  draft: string | null;
  outcome: string;
}

export interface ChartedTask {
  task: string;
  title: string;
  kind: string;
  projects: string[];
  waiting: string | null;
  waitsOn: WaitsOn;
}

export interface GivenAnswer {
  option: string | null;
  text: string;
}
