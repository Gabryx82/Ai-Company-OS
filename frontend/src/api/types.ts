// Types of the control plane, derived from the generated contract
// (src/api/schema.d.ts, from docs/api/openapi.json -- never edited by hand).
//
// Since PHASE 32 (TD-47) the contract states, for every response record, that each
// field is always present and which ones may be null (`@Nullable` on the server,
// checked against every JSON response of its test suite by ResponseContractTest):
// the aliases below use the generated types as they are, and only narrow an enum
// or a list where the server is stricter than its schema. `Wire<T>` is kept for the
// shapes that are also request bodies (a Blueprint block's structure), where the
// contract stays loose because a client may omit a field.
import type { components } from "./schema";

type S = components["schemas"];
type Wire<T> = { [K in keyof T]-?: Exclude<T[K], undefined> | null };

export type TaskStatus = NonNullable<S["TaskResponse"]["status"]>;
export type TaskPriority = NonNullable<S["TaskResponse"]["priority"]>;
export type RunStatus = NonNullable<S["RunResponse"]["status"]>;
export type ProjectStatus = NonNullable<S["ProjectResponse"]["status"]>;

export type Task = S["TaskResponse"] & {
  id: number;
  title: string;
  status: TaskStatus;
  priority: TaskPriority;
};

export type Agent = S["AgentResponse"] & {
  id: number;
  name: string;
  role: string;
  specialization: string;
  active: boolean;
  status: "ACTIVE" | "INACTIVE";
};

export type Project = S["ProjectResponse"] & {
  id: number;
  name: string;
  status: ProjectStatus;
};

export type Run = S["RunResponse"] & {
  id: number;
  taskId: number;
  /** Null once the agent has been deleted (PHASE 30): deletedAgentName then says who it was. */
  agentId: number | null;
  status: RunStatus;
  systemPrompt: string;
  userPrompt: string;
  correlationId: string;
  requestedBy: string;
  createdAt: string;
};

export type Suggestion = S["Suggestion"] & {
  agentId: number;
  name: string;
  score: number;
  matchedTerms: string[];
};

export type ModelInfo = S["ModelInfo"] & { id: string; provider: string; available: boolean; billed: boolean };
export type ModelList = { defaultModel: string | null; models: ModelInfo[] };

export type TaskCreate = S["TaskCreateRequest"];
export type TaskUpdate = S["TaskUpdateRequest"];
export type AgentWrite = S["AgentCreateRequest"];
export type ProjectWrite = S["ProjectCreateRequest"];

export const TASK_STATUSES: TaskStatus[] = ["OPEN", "IN_PROGRESS", "DONE"];
export const TASK_PRIORITIES: TaskPriority[] = ["LOW", "MEDIUM", "HIGH"];

/** The four edges of ADR-014, and where each one starts. */
export const TRANSITIONS = {
  start: "OPEN",
  complete: "IN_PROGRESS",
  stop: "IN_PROGRESS",
  reopen: "DONE",
} as const satisfies Record<string, TaskStatus>;
export type Transition = keyof typeof TRANSITIONS;

// --- PHASE 8: the ecosystem catalogs (ADR-018, ADR-019) -----------------------

export type Software = S["SoftwareResponse"] & {
  id: number;
  key: string;
  name: string;
  category: NonNullable<S["SoftwareResponse"]["category"]>;
  role: string;
  capabilities: string[];
  projectTypes: string[];
  launchKind: NonNullable<S["SoftwareResponse"]["launchKind"]>;
  executableArgs: string[];
  openFolder: boolean;
  embeddable: boolean;
  executionTarget: boolean;
  enabled: boolean;
  availability: NonNullable<S["SoftwareResponse"]["availability"]>;
  launchable: boolean;
  version: number;
  /** PHASE 32 (TD-68): shipped with AI Company OS -- disabled, never deleted. */
  catalog: boolean;
};
export type SoftwareCategory = Software["category"];
export type Availability = Software["availability"];
export type LaunchResult = S["LaunchResponse"] & { key: string; command: string[]; folderOpened: boolean };

export type Provider = S["ProviderResponse"] & {
  key: string;
  name: string;
  kind: NonNullable<S["ProviderResponse"]["kind"]>;
  billing: NonNullable<S["ProviderResponse"]["billing"]>;
  status: NonNullable<S["ProviderResponse"]["status"]>;
};
export type CatalogModel = S["ModelResponse"] & {
  inputPricePerMtok?: number | null;
  outputPricePerMtok?: number | null;
  key: string;
  providerKey: string;
  displayName: string;
  role: NonNullable<S["ModelResponse"]["role"]>;
  capabilities: string[];
  lifecycle: NonNullable<S["ModelResponse"]["lifecycle"]>;
  version: number;
};
// --- PHASE 33: the file explorer (ADR-039) ------------------------------------
export type ProjectFileEntry = S["ProjectFileEntry"];
/** The console's quick assistant: what was said, and the answer with the model that gave it. */
export type AssistantTurn = S["AssistantTurn"];
export type AssistantAnswer = S["AssistantAnswer"];
export type ProjectDirectoryListing = S["ProjectDirectoryListing"];
export type ProjectFileView = S["ProjectFileView"];
export type ModelQuota = S["ModelQuotaResponse"];

export type ModelCatalog = {
  models: CatalogModel[];
  uncatalogued: { key: string; provider: string; available: boolean; billed: boolean }[];
  engineReachable: boolean;
  engineDefault: string | null;
};

/** PHASE 35 (ADR-041): what the agents consumed, as measured. */
export type MeasuresReport = S["MeasuresReport"];
export type RunMeasure = S["RunMeasure"];
export type GroupMeasure = S["GroupMeasure"];
export type HandoffMeasure = S["HandoffMeasure"];

export type UsageWindow = S["UsageWindowResponse"] & {
  key: string;
  name: string;
  subject: string;
  source: NonNullable<S["UsageWindowResponse"]["source"]>;
  windowKind: NonNullable<S["UsageWindowResponse"]["windowKind"]>;
  status: NonNullable<S["UsageWindowResponse"]["status"]>;
  byModel: { model: string; tokens: number }[];
  version: number;
};

// --- PHASE 9-11: workspace, plan, orchestration (ADR-020, 021, 022) -----------
//
// These responses nest objects. Since PHASE 32 (TD-47) the contract says, for every
// response record, that each field is present and which ones may be null
// (`@Nullable` on the server, checked against every response of its test suite),
// so the generated types are used as they are, nested fields included.

export type ProjectTypeInfo = S["ProjectTypeInfo"];
export type ScaffoldEntry = S["ScaffoldEntry"];
export type WorkspaceDocument = S["Document"];
export type WorkspaceDocuments = S["Documents"];
export type Phase = S["PhaseResponse"] & { tasks: Task[] };
export type PlanRun = S["PlanRunResponse"];
export type Plan = { project: Project; phases: Phase[]; runs: PlanRun[] };
export type Orchestration = S["Orchestration"];
/** PHASE 36 (ADR-042): what the agent would find if the task went to a target now. */
export type Readiness = S["Readiness"];
export type ReadinessItem = S["ReadinessItem"];
export type HandoffOutcome = S["HandoffResult"];
export type Handoff = S["HandoffResponse"];
/** PHASE 32 (TD-49): what the OpenCode session a handoff opened is doing. */
export type OpenCodeSession = S["OpenCodeSession"];
export type Review = S["ReviewResponse"];
/** PHASE 32 (TD-38): one edge a task took -- who, when, through what. */
export type TaskMove = S["TaskTransitionResponse"];
/** PHASE 32 (TD-55): what a task produced -- a run's output, or the Esito of its document. */
export type TaskOutcome = S["TaskOutcome"];
/** PHASE 32 (TD-45): what the operator's work says about the level they could work at. */
export type Learning = S["Learning"];
/** PHASE 32 (TD-63): an AI action asked about a Blueprint block, with what its task produced. */
export type BlueprintAiAction = S["BlueprintAiActionView"];
/** PHASE 32 (TD-71): an entry of the shipped catalog an admin retired. */
export type CatalogRetirement = S["Retirement"];
export type AutonomyLevel = NonNullable<S["ProjectResponse"]["autonomyLevel"]>;
export type ProjectType = NonNullable<S["ProjectResponse"]["projectType"]>;

// --- PHASE 12-13: agent ecosystem and daily work (ADR-023) ---------------------

export type Resource = S["ResourceResponse"];
export type AgentProfile = S["AgentProfileResponse"];
export type AgentTemplate = S["Template"];
export type InstalledAgent = S["Installed"];
export type DailyItem = S["DailyResponse"];

// --- PHASE 15: people and sessions (ADR-024) ------------------------------------

export type Role = "ADMIN" | "OPERATOR";
export interface UserInfo {
  id: number;
  username: string;
  displayName: string | null;
  role: Role;
  enabled: boolean;
  mustChangePassword: boolean;
  lastLoginAt: string | null;
  passwordChangedAt: string | null;
  version: number;
}
export interface Me { name: string; role: Role; kind: "USER" | "SERVICE"; user: UserInfo | null }
export interface SecurityEventInfo {
  id: number; occurredAt: string; type: string; principal: string | null; source: string | null; detail: string | null;
}

// --- PHASE 16: Agent -> Model -> Provider -> Execution Target (ADR-025) -----------

export type Delivery = "ENGINE_RUN" | "CLI_PROMPT" | "IDE_FOLDER" | "APP_PASTE" | "APP_LINK" | "WEB_PASTE" | "MANUAL";
export interface ExecutionTarget {
  key: string; name: string; software: string | null; delivery: Delivery; providers: string[];
  contextFile: string | null; howItWorks: string;
  /** PHASE 34: the app's own link, for an APP_LINK target (Claude Desktop's claude://code/new). */
  link: string | null;
}
export interface Binding {
  model: { key: string; displayName: string; role: string | null; lifecycle: string | null; replacedBy: string | null;
    catalogued: boolean; engineRunnable: boolean } | null;
  provider: { key: string; name: string; kind: string | null; billing: string | null; status: string | null } | null;
  target: { key: string; name: string; delivery: Delivery | null; software: string | null; availability: string | null;
    providers: string[]; contextFile: string | null; howItWorks: string | null };
  valid: boolean; problems: string[]; warnings: string[]; summary: string;
}
export interface AgentRef { id: number; name: string; role: string }
export interface ResourceRef { key: string; name: string; kind: string; description: string | null; configuration: string | null }
export type AgentOrigin = "SEED" | "TEMPLATE" | "USER";
export interface AgentConfiguration {
  id: number; name: string; role: string; specialization: string; description: string | null; capabilities: string[];
  status: "ACTIVE" | "INACTIVE"; parent: AgentRef | null; children: AgentRef[];
  domain: string | null; systemPrompt: string | null; responsibilities: string | null; limits: string | null;
  outputFormat: string | null; directives: string[]; contextPolicy: string | null;
  resources: Record<string, ResourceRef[]>; software: { key: string; name: string }[];
  model: string | null; executionTarget: string; binding: Binding;
  origin: AgentOrigin; defaults: Record<string, unknown> | null; modified: string[];
  customizedAt: string | null; customizedBy: string | null; version: number;
}
export interface AgentConfigurationWrite {
  name?: string; role: string; specialization: string; description?: string | null; capabilities?: string;
  domain?: string | null; systemPrompt?: string | null; responsibilities?: string | null; limits?: string | null;
  outputFormat?: string | null; directives?: string; contextPolicy?: string | null; parentId?: number | null;
  model?: string | null; executionTarget: string;
}

// --- PHASE 19: skills and knowledge as files (ADR-026) -----------------------------

export interface LibraryInfo { root: string; exists: boolean; skills: number; knowledge: number; layout: string }
export interface ResourceFile {
  key: string; relativePath: string; absolutePath: string; exists: boolean; content: string | null;
  modified: string | null; version: number;
}
export interface LibrarySync { root: string; created: string[]; updated: string[]; invalid: string[] }

// --- PHASE 20: deleting for real (ADR-027); the preview is a DeletionPreview (TD-72) ---

export type TasksPolicy = "DETACH" | "DELETE";

// --- PHASE 30: everything created here can be removed here (ADR-035) -------------------

/**
 * What a delete would do, the same shape for every kind of thing: what goes,
 * what is detached and stays, what is kept, which files leave the disk, and --
 * when it cannot happen -- why (`blockers`, and `allowed` false).
 */
export interface DeletionPreview {
  kind: string; subjects: { id: string; name: string }[]; deletes: string[]; detaches: string[]; keeps: string[];
  files: string[]; blockers: string[]; allowed: boolean;
}
export type SubAgentsPolicy = "DETACH" | "DELETE";
export type InProgressPolicy = "BLOCK" | "STOP";
export interface PlannedAgent {
  templateKey: string; name: string; role: string; parentName: string | null; outcome: "CREATED" | "EXISTING";
}

// --- PHASE 21: the ecosystem starts with AI Company OS (ADR-028) -----------------------

export type EcosystemStatus = "NEVER" | "ALREADY_RUNNING" | "STARTING" | "RUNNING" | "FAILED";
export interface EcosystemServiceInfo {
  key: string; name: string; url: string | null; healthUrl: string | null; command: string | null; availability: string;
  autostart: boolean; position: number; timeoutSeconds: number; lastStatus: EcosystemStatus; lastMessage: string | null;
  lastAttemptAt: string | null; version: number;
  /** PHASE 32 (TD-69): added by an admin, so it can be taken out again; the defaults cannot. */
  removable: boolean;
}

// --- PHASE 22: the integrated terminal (ADR-029) --------------------------------------

/** PHASE 38 (ADR-048): the machine the control plane runs on, with the names of its terminal, trash and file manager. */
export type HostInfo = S["HostResponse"];

export interface TerminalShell { key: string; name: string; available: boolean; detail: string | null }
export interface TerminalTicket { ticket: string; shell: string; directory: string; command: string[]; expiresAt: string }
/** A running shell of mine (ADR-029 §5): shown on a socket, or detached since `detachedAt`. */
export interface TerminalSession { id: string; shell: string; directory: string; startedAt: string; attached: boolean; detachedAt: string | null }

// --- PHASE 23: the code graph of a project (ADR-030) ------------------------------------

export interface CodeNode { id: string; label: string; kind: "FILE" | "MANIFEST" | "EXTERNAL"; language: string; directory: string; lines: number }
export interface CodeEdge { source: string; target: string; kind: "IMPORT" | "USES" | "DECLARES" }
export interface CodeGraph {
  generatedAt: string; files: number; truncated: boolean; languages: Record<string, number>; nodes: CodeNode[];
  edges: CodeEdge[]; cycles: string[][]; mostImported: { id: string; importedBy: number }[]; externals: number;
  taskLinks: { taskId: number; code: string | null; title: string; file: string }[];
  /** PHASE 32 (TD-46): from the Blueprint's call graph, when the project has one. */
  methodCalls?: number; mostCalled?: { method: string; calledBy: number }[];
}

// --- PHASE 24: cost governance (ADR-031) --------------------------------------------------

export interface CostSummary {
  from: string; to: string; totalUsd: number;
  providers: { providerKey: string; providerName: string; billing: string; runs: number; inputTokens: number;
    outputTokens: number; costUsd: number; runsWithoutPrice: number }[];
  models: { model: string; providerKey: string; runs: number; inputTokens: number; outputTokens: number; costUsd: number;
    inputPricePerMtok: number | null; outputPricePerMtok: number | null }[];
  /** PHASE 30: a deleted agent's spend stays under its name, with agentId null. */
  agents: { agentId: number | null; agentName: string; runs: number; tokens: number; costUsd: number }[];
  budgets: { providerKey: string; providerName: string | null; monthlyLimitUsd: number; alertPercent: number;
    spentThisMonthUsd: number; percent: number; alert: boolean; exceeded: boolean; version: number }[];
}

// --- PHASE 28: the Project Blueprint (ADR-033) ---------------------------------------------

/** Every field present (possibly null), and the named ones never null. */
type Present<T, K extends keyof T> = Wire<T> & { [P in K]-?: NonNullable<T[P]> };

export type NodeKind = NonNullable<S["BlueprintBlock"]["kind"]>;
export type BlueprintLayer = NonNullable<S["BlueprintBlock"]["layer"]>;
export type BlueprintFamily = NonNullable<S["BlueprintBlock"]["family"]>;
export type NodeOrigin = NonNullable<S["BlueprintBlock"]["origin"]>;
export type NodeStatus = NonNullable<S["BlueprintBlock"]["status"]>;
export type PathState = NonNullable<S["BlueprintBlock"]["pathState"]>;
export type RelationType = NonNullable<S["BlueprintRelation"]["relation"]>;
export type RelationFamily = NonNullable<S["BlueprintRelation"]["family"]>;
export type EdgeOrigin = NonNullable<S["BlueprintRelation"]["origin"]>;
export type StructureSection = NonNullable<S["BlueprintBlockDetail"]["section"]>;
export type AiAction = NonNullable<S["BlueprintActionRequest"]["action"]>;
export type ProposalKind = NonNullable<S["BlueprintProposal"]["kind"]>;

export type CodeMember = Present<S["CodeMember"], "name" | "annotations">;
export type CodeMethod = Present<S["CodeMethod"], "name" | "parameters" | "annotations" | "exceptions" | "calls" | "callTargets" | "isStatic">;
/** The server normalises every list of a structure to [] (CodeStructure.normalized): they are never null. */
type StructureLists = "implementsTypes" | "annotations" | "fields" | "methods" | "dependencies" | "exceptions" | "relatedTests"
  | "inputs" | "calls" | "calledBy" | "statusCodes" | "exports" | "imports" | "props" | "hooks" | "columns";
export type CodeStructure = Omit<S["CodeStructure"], StructureLists> & {
  implementsTypes: string[]; annotations: string[]; fields: CodeMember[]; methods: CodeMethod[]; dependencies: string[];
  exceptions: string[]; relatedTests: string[]; inputs: string[]; calls: string[]; calledBy: string[];
  statusCodes: string[]; exports: string[]; imports: string[]; props: string[]; hooks: string[]; columns: string[];
};

export type BlueprintBlock = Present<S["BlueprintBlock"], "id" | "key" | "kind" | "layer" | "family" | "origin" | "status"
  | "pathState" | "name" | "tags" | "expanded" | "expandable" | "members" | "version">;
export type BlueprintConnection = Present<S["BlueprintConnection"], "edgeId" | "relation" | "origin" | "nodeId" | "nodeName" | "nodeKind">;
export type BlueprintBlockDetail = Omit<Present<S["BlueprintBlockDetail"], "id" | "key" | "kind" | "layer" | "family" | "section"
  | "origin" | "status" | "pathState" | "name" | "tags" | "overrides" | "expanded" | "expandable" | "version">,
  "structure" | "incoming" | "outgoing"> & { structure: CodeStructure; incoming: BlueprintConnection[]; outgoing: BlueprintConnection[] };
export type BlueprintRelation = Present<S["BlueprintRelation"], "id" | "source" | "target" | "relation" | "family" | "origin" | "version">;
export interface BlueprintPoint { x: number; y: number }
export interface BlueprintCanvasLayout { positions: Record<string, BlueprintPoint>; version: number }
export type BlueprintScanReport = Present<S["BlueprintScanReport"], "id" | "startedAt" | "finishedAt" | "files" | "nodesDetected"
  | "edgesDetected" | "nodesAdded" | "nodesMissing" | "unresolved" | "languages">;
export type BlueprintMetrics = Present<S["BlueprintMetrics"], "totalNodes" | "files" | "classes" | "endpoints" | "databaseEntities"
  | "tests" | "detectedRelations" | "manualRelations" | "proposedRelations" | "unresolvedRelations" | "missingNodes"
  | "byLayer" | "byFamily">;
export interface BlueprintGraph {
  projectId: number; archived: boolean; workspaceReady: boolean; nodes: BlueprintBlock[]; edges: BlueprintRelation[];
  layout: BlueprintCanvasLayout; lastScan: BlueprintScanReport | null; metrics: BlueprintMetrics; pendingProposals: number;
}
export type BlueprintSnippet = Present<S["BlueprintSnippet"], "path" | "startLine" | "endLine" | "text" | "truncated">;
export type BlueprintProposal = Present<S["BlueprintProposal"], "id" | "kind" | "status" | "filePath" | "title" | "diff"
  | "proposedBy" | "createdAt" | "version">;
export type BlueprintActionOutcome = Present<S["BlueprintActionOutcome"], "taskId" | "taskTitle" | "action">;
export type BlueprintKindInfo = Present<S["BlueprintKindInfo"], "kind" | "label" | "family" | "defaultLayer" | "section" | "column">;
export type BlueprintRelationInfo = Present<S["BlueprintRelationInfo"], "relation" | "label" | "family" | "description">;
export type BlueprintActionInfo = Present<S["BlueprintActionInfo"], "action" | "label" | "description">;
export interface BlueprintVocabulary {
  kinds: BlueprintKindInfo[]; relations: BlueprintRelationInfo[]; actions: BlueprintActionInfo[];
  statuses: NodeStatus[]; pathStates: PathState[]; proposalKinds: ProposalKind[];
}
/** What a client sends for a block (PUT semantics: every field). */
export type BlueprintBlockWrite = S["BlueprintBlockRequest"];
export type BlueprintRelationWrite = S["BlueprintRelationRequest"];
export type BlueprintProposalWrite = S["BlueprintProposalRequest"];

// --- PHASE 31: the Knowledge Hub across applications and marketplaces (ADR-036) ---------------

export type HubScope = "LIBRARY" | "PERSONAL" | "PLUGIN" | "SYSTEM" | "ACCOUNT" | "INSTRUCTIONS" | "KNOWLEDGE" | "PROJECT";
export type HubKind = "SKILL" | "PLUGIN" | "CONNECTOR" | "KNOWLEDGE";
export type CopyStatus = "IN_SYNC" | "OUTDATED" | "MODIFIED" | "CONFLICT" | "ORPHAN";
export interface HubCategory { key: string; label: string }
export interface HubAgentRef { id: number; name: string; target: string }
export interface HubLocation {
  id: string; label: string; scope: HubScope; path: string; exists: boolean; writable: boolean; readers: string[]; count: number;
}
export interface HubApp {
  id: string; name: string; description: string; detected: boolean; software: string | null; targets: string[];
  agents: HubAgentRef[]; locations: HubLocation[]; count: number; installable: boolean;
}
export interface HubProvenance {
  provider: string; providerName: string; reference: string; sourceUrl: string | null; installedVersion: string | null;
  latestVersion: string | null; installedAt: string | null; checkedAt: string | null; updateAvailable: boolean;
  localChanges: boolean; checkError: string | null;
}
export interface HubCopy { app: string; location: string; skillId: string; path: string; status: CopyStatus; deployedAt: string | null }
export interface HubSkill {
  id: string; app: string; location: string; scope: HubScope; kind: string; name: string;
  description: string | null; category: string; categoryLabel: string; plugin: string | null; pluginVersion: string | null;
  marketplace: string | null; enabled: boolean | null; version: string | null; path: string | null; writable: boolean;
  modified: string | null; libraryKey: string | null; copyStatus: CopyStatus | null; provenance: HubProvenance | null;
  copies: HubCopy[] | null; updateAvailable: boolean;
  /** PHASE 31 review: a plugin's components, a connector's transport and providers -- label by label, never a secret. */
  details: Record<string, string> | null;
  /** PHASE 32 (TD-76): the category is the operator's, not the heuristic's. */
  categoryChosen?: boolean;
}
export interface HubSummary {
  total: number; apps: number; libraryEntries: number; updates: number; copies: number;
  skills: number; plugins: number; connectors: number; knowledge: number;
}
export interface HubInstalled {
  scannedAt: string; lastSync: string | null; syncIntervalSeconds: number; apps: HubApp[]; skills: HubSkill[];
  categories: HubCategory[]; notes: string[]; summary: HubSummary;
}
export interface HubPackageFile { path: string; size: number }
export interface HubFoundDetail { skill: HubSkill; content: string; truncated: boolean; files: HubPackageFile[] | null; folder: string }
export interface HubSyncEvent {
  id: number; at: string; change: "ADDED" | "REMOVED" | "MODIFIED"; app: string; location: string; name: string; path: string;
  detail: string | null;
}
export interface HubSyncReport {
  at: string; firstRun: boolean; total: number; added: number; removed: number; modified: number; events: HubSyncEvent[];
  libraryCreated: string[]; libraryUpdated: string[]; libraryInvalid: string[];
}
/** What a catalog offers: skills, plugins or connectors (MCP servers). */
export type HubOfferKind = "SKILL" | "PLUGIN" | "CONNECTOR";
export interface HubMarketplace {
  key: string; name: string; description: string; homepage: string; searchUrl: string | null;
  api: "SKILLS_SH" | "CLAWHUB" | "GITHUB" | "CLAUDE_MARKETPLACE" | "CODEX_MARKETPLACE" | "MCP_REGISTRY" | null;
  repo: string | null; official: boolean; community: boolean;
  /** null: skills, the first kind the Marketplace knew. */
  kind?: HubOfferKind | null; marketplace?: string | null; targets?: string[] | null;
}
export interface HubResult {
  provider: string; ref: string; name: string; description: string | null; author: string | null; source: string | null;
  installs: number | null; version: string | null; url: string | null; suspicious: boolean;
  kind?: HubOfferKind | null; targets?: string[] | null; details?: Record<string, string> | null;
}
export interface HubSearchResults { results: HubResult[]; errors: { provider: string; message: string }[] }
export interface HubPreview {
  provider: string; ref: string; name: string; description: string | null; version: string | null; sourceUrl: string | null;
  files: HubPackageFile[] | null; skillMd: string | null; security: string | null; warnings: string[] | null;
}
/** Something a connector needs from the operator: a header or an environment variable (an API key...). */
export interface HubConnectorInput {
  /** PHASE 32: URL a part of a remote address, ARG a command-line argument (TD-89), CONFIG a plugin option (TD-88). */
  name: string; kind: "ENV" | "HEADER" | "URL" | "ARG" | "CONFIG"; required: boolean; secret: boolean; description: string | null; defaultValue: string | null;
}
/** How a plugin or connector would reach one application: its CLI, Claude Desktop's file, or a step in the app. */
export interface HubInstallPlan {
  app: string; appName: string; available: boolean; method: "CLI" | "CONFIG" | "MANUAL"; command: string | null; note: string | null;
}
export interface HubExtensionPreview {
  provider: string; ref: string; kind: HubOfferKind; name: string; installName: string; description: string | null;
  version: string | null; sourceUrl: string | null; details: Record<string, string>; inputs: HubConnectorInput[];
  targets: HubInstallPlan[]; warnings: string[];
}
/** REMOVED: PHASE 32 (TD-90), taken out of the application. */
export type HubInstallStatus = "INSTALLED" | "NEEDS_CONFIRMATION" | "MANUAL" | "FAILED" | "REMOVED";
export interface HubInstallOutcome {
  target: string; status: HubInstallStatus; message: string | null; command: string | null; output: string | null;
  /** The sha256 of a plugin's declared command, sent back once the operator approved it. */
  confirmation: string | null; software: string | null;
}
export interface HubDeployResult { app: string; outcome: string; path: string | null; backup: string | null; message: string | null }
export interface HubInstallResult { key: string; name: string; filePath: string | null; copies: HubDeployResult[] }
export interface HubCopyTarget {
  app: string; appName: string; available: boolean; path: string;
  status: "NONE" | "FOREIGN" | CopyStatus; deployedAt: string | null; skillId: string | null;
}
export type HubUpdateType = "MARKETPLACE" | "SOURCE" | "COPY" | "PULL" | "PLUGIN" | "CONNECTOR";
export interface HubUpdateItem {
  id: string; type: HubUpdateType; app: string; name: string; key: string | null; from: string | null; to: string | null;
  detail: string | null; applicable: boolean; needsOverwrite: boolean; software: string | null; command: string | null;
}
export interface HubUpdates { checkedAt: string | null; items: HubUpdateItem[]; errors: string[] }
export interface HubApplied { id: string; outcome: "UPDATED" | "CONFLICT" | "FAILED" | "SKIPPED"; message: string | null }

// PHASE 37 (ADR-043): the agents made here, in the tools around AI Company OS.
export type AgentSyncState = "IN_SYNC" | "BEHIND" | "NOT_PUBLISHED" | "NOT_APPLICABLE" | "MISSING" | "ADOPTED" | "UNAVAILABLE"
  | "READING";
export type AgentSyncCell = Omit<S["AgentSyncCell"], "state"> & { state: AgentSyncState };
export type AgentSyncTool = S["AgentSyncTool"];
export type AgentSyncRow = Omit<S["AgentSyncRow"], "cells"> & { cells: AgentSyncCell[] };
export type AgentSyncOverview = Omit<S["AgentSyncOverview"], "agents"> & { agents: AgentSyncRow[] };
export type AgentSyncResult = S["AgentSyncResult"];
export type AgentSyncReport = S["AgentSyncReport"];
export type ImportableAgent = S["ImportableAgent"];
export type ImportedAgent = S["ImportedAgent"];

// ADR-045: OpenClaw inside the console -- its Control UI cannot be framed.
export type OpenClawAvailability = "AVAILABLE" | "NOT_INSTALLED" | "NOT_CONFIGURED" | "UNREACHABLE";
export type OpenClawControlUiState = "IDLE" | "OPENING" | "OPENED" | "FAILED";
export type OpenClawMessageState = "RUNNING" | "DONE" | "FAILED";
export type OpenClawAgent = S["OpenClawAgent"];
export type OpenClawSession = S["OpenClawSession"];
export type OpenClawControlUi = Omit<S["OpenClawControlUi"], "state"> & { state: OpenClawControlUiState };
export type OpenClawOverview = Omit<S["OpenClawOverview"], "availability" | "controlUi"> & {
  availability: OpenClawAvailability; controlUi: OpenClawControlUi;
};
export type OpenClawMessage = Omit<S["OpenClawMessage"], "state"> & { state: OpenClawMessageState };
export type OpenClawTerminal = S["OpenClawTerminal"];

// PHASE 37 (ADR-044): learning that is done, not read.
export type LearningMode = "TEACH" | "RECAP" | "NONE";
export type LearningOverview = S["LearningOverview"];
export type LessonSummary = S["LessonSummary"];
export type LessonView = S["LessonView"];
export type LessonStep = S["StepView"];
export type LessonExercise = S["ExerciseView"];
export type LessonPrediction = S["PredictionView"];
export type StepCheck = S["StepCheck"];
export type ExerciseResult = S["ExerciseResult"];
export type ReviewDeck = S["ReviewDeck"];
export type ReviewCard = S["ReviewCard"];

// PHASE 37 (ADR-047): what each agent did, step by step, and what it changed since its handoff.
export type JournalKind = NonNullable<S["JournalEntry"]["kind"]>;
export type JournalEntry = S["JournalEntry"] & { kind: JournalKind };
export type ChangeStatus = NonNullable<S["ChangedFile"]["status"]>;
export type ChangedFile = S["ChangedFile"] & { status: ChangeStatus };
export type TaskChanges = Omit<S["TaskChanges"], "files"> & { files: ChangedFile[] };
export type DiffLine = S["DiffLine"] & { kind: "CONTEXT" | "ADDED" | "REMOVED" };
export type DiffHunk = Omit<S["DiffHunk"], "lines"> & { lines: DiffLine[] };
export type FileDiff = Omit<S["FileDiff"], "hunks" | "status"> & { status: ChangeStatus; hunks: DiffHunk[] };
