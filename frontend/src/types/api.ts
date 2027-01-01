export interface HealthStatusResponse {
  status: string;
  service: string;
  timestamp: string;
  discoveryStatus: string;
}

export interface ReviewResponse {
  id: string;
  transactionId: string;
  commissionId?: string | null;
  reviewerId: string;
  revieweeId: string;
  authorDisplayName: string;
  rating: number;
  comment?: string | null;
  visibilityStatus: "PUBLISHED" | "HIDDEN";
  publishedAt: string;
  hiddenAt?: string | null;
  createdAt: string;
}

export type InstitutionRepresentativeScope = "MANAGER" | "CURATOR_DELEGATE" | "VIEWER";
export type InstitutionRepresentativeStatus = "ACTIVE" | "REVOKED";

export interface InstitutionRepresentative {
  institutionId: string;
  userId: string;
  permissionScope: InstitutionRepresentativeScope;
  status: InstitutionRepresentativeStatus;
  assignedById?: string | null;
  assignedAt: string;
}

export interface ArtworkSummary {
  id: string;
  title: string;
  artistId: string;
  artistName: string;
  imageUrl: string;
  medium: string;
  dimensions: string;
  year: number;
  priceEtb: number;
  status: "Available" | "In auction" | "Reserved" | "Sold" | "Exhibited";
}

export type ApplicationStatus = "PENDING" | "APPROVED" | "REJECTED";

export interface ArtistApplicationRequest {
  displayName: string;
  location?: string;
  primaryMedium: string;
  websiteUrl?: string;
  statement: string;
  portfolioUrls: string[];
  declarationsConfirmed: boolean;
  invitationToken?: string;
}

export interface ArtistApplicationResponse {
  id: string;
  applicantId: string;
  status: ApplicationStatus;
  displayName: string;
  location?: string | null;
  primaryMedium: string;
  websiteUrl?: string | null;
  portfolioUrls: string[];
  statement: string;
  reviewerNote?: string | null;
  submittedAt: string;
  reviewedAt?: string | null;
}

export interface ArtistApplicationHistoryEntry {
  id: string;
  applicationId: string;
  actorId?: string | null;
  action: "SUBMITTED" | "UPDATED" | "APPROVED" | "REJECTED" | "RESUBMITTED";
  previousStatus?: string | null;
  newStatus: string;
  note?: string | null;
  createdAt: string;
}

export interface AdminDecisionRequest {
  decision: "APPROVE" | "REJECT";
  reason?: string;
}

export interface AdminApplicationPageResponse {
  items: ArtistApplicationResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export type InvitationStatus = "ISSUED" | "ACCEPTED" | "EXPIRED" | "REVOKED";

export interface ArtistInvitationRequest {
  inviteeEmail: string;
  note?: string;
}

export interface ArtistInvitationResponse {
  id: string;
  token: string;
  inviteeEmail: string;
  invitedById: string;
  note?: string | null;
  status: InvitationStatus;
  expiresAt: string;
  acceptedAt?: string | null;
  createdAt: string;
}

export interface CuratorApplicationRequest {
  curatorialBio: string;
  affiliatedInstitution?: string;
  portfolioUrls?: string[];
  invitationToken?: string;
}

export interface CuratorApplicationResponse {
  id: string;
  applicantId: string;
  status: ApplicationStatus;
  curatorialBio: string;
  affiliatedInstitution?: string | null;
  portfolioUrls: string[];
  invitationToken?: string | null;
  reviewerNote?: string | null;
  submittedAt: string;
  reviewedAt?: string | null;
}

export interface CuratorInvitationResponse {
  id: string;
  token: string;
  inviteeEmail: string;
  invitedById: string;
  note?: string | null;
  status: InvitationStatus;
  expiresAt: string;
  acceptedAt?: string | null;
  createdAt: string;
}

export type LifecycleState = "DRAFT" | "PUBLISHED" | "ARCHIVED";
export type Visibility = "PUBLIC" | "UNLISTED" | "PRIVATE";
export type SaleAvailabilityStatus = "AVAILABLE" | "RESERVED" | "SOLD";

export interface ArtistArtwork {
  id: string;
  title: string;
  imageUrl: string;
  medium: string;
  dimensions: string;
  year: number;
  description?: string | null;
  creationDate?: string | null;
  tags: string[];
  lifecycleState: LifecycleState;
  visibility: Visibility;
  saleAvailabilityStatus: "Available" | "Reserved" | "Sold" | "In auction" | "Exhibited";
  auctionParticipationStatus: string;
  authenticityDeclaration?: string | null;
  authenticityEvidenceUrl?: string | null;
}

export interface UpdateArtworkMetadataRequest {
  title: string;
  description?: string | null;
  tags: string[];
  medium: string;
  dimensions: string;
  creationDate?: string | null;
}

export type ArtworkSubmissionType = "AUCTION" | "CURATED_EXHIBITION";
export type ArtworkReviewStatus = "PENDING" | "APPROVED" | "REJECTED";

export interface ArtworkSubmission {
  id: string;
  artworkId: string;
  ownerId: string;
  type: ArtworkSubmissionType;
  targetReference: string;
  details: string;
  status: ArtworkReviewStatus;
  reviewerId?: string | null;
  decisionNote?: string | null;
  createdAt: string;
  decidedAt?: string | null;
}

export type SensitiveArtworkChangeType = "PRIMARY_IMAGE" | "OWNERSHIP" | "PROVENANCE" | "AUTHENTICITY";

export interface SensitiveArtworkChange {
  id: string;
  artworkId: string;
  ownerId: string;
  changeType: SensitiveArtworkChangeType;
  requestedValue: string;
  evidenceReference: string;
  status: ArtworkReviewStatus;
  reviewerId?: string | null;
  decisionNote?: string | null;
  createdAt: string;
  decidedAt?: string | null;
}

export interface SensitiveArtworkChangeRequest {
  changeType: SensitiveArtworkChangeType;
  requestedValue: string;
  evidenceReference: string;
}

export interface UpdateSaleAvailabilityRequest {
  status: SaleAvailabilityStatus;
  reason?: string;
}

export interface ArtworkStatusHistoryEntry {
  id: string;
  artworkId: string;
  dimension: string;
  previousValue?: string | null;
  newValue: string;
  actorId: string;
  reason?: string | null;
  createdAt: string;
}

export interface ArtworkDraftDetail extends ArtworkSummary {
  category?: string | null;
  description?: string | null;
  lifecycleState: LifecycleState;
  visibility: Visibility;
  authenticityConfirmed: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface UpdatePendingApplicationRequest {
  displayName: string;
  location?: string;
  primaryMedium: string;
  websiteUrl?: string;
  statement: string;
  portfolioUrls: string[];
}

export interface PrivateDraftRequest {
  title: string;
  medium: string;
  dimensions: string;
  year: number;
  priceEtb: number;
  category?: string;
  description?: string;
  imageUrl?: string;
  authenticityConfirmed: boolean;
}

export interface PendingArtistWorkspaceResponse {
  application: ArtistApplicationResponse;
  privateDrafts: ArtworkDraftDetail[];
  publishingAllowed: boolean;
  adminView: boolean;
}

export type InstitutionType = "GALLERY" | "MUSEUM" | "ART_SPACE" | "FOUNDATION" | "CULTURAL_CENTER";

export type VerificationStatus = "UNVERIFIED" | "PENDING" | "VERIFIED" | "REVOKED";

export interface InstitutionRequest {
  name: string;
  institutionType?: InstitutionType;
  location: string;
  description: string;
  websiteUrl?: string;
}

export interface InstitutionProfile {
  id: string;
  name: string;
  institutionType: InstitutionType;
  location: string;
  description: string;
  websiteUrl?: string | null;
  verificationStatus: VerificationStatus;
  verifiedPrivilegesEnabled: boolean;
  canManage: boolean;
  canManageRepresentatives: boolean;
  createdById: string;
  createdAt: string;
  updatedAt: string;
}

export type NotificationCategory =
  | "MESSAGES"
  | "TRANSACTIONS"
  | "AUCTIONS"
  | "EXHIBITIONS"
  | "FOLLOWED_ACCOUNTS"
  | "MODERATION"
  | "SECURITY";

export interface NotificationItem {
  id: string;
  category: NotificationCategory;
  title: string;
  body?: string | null;
  read: boolean;
  archived: boolean;
  sourceEventType: string;
  sourceEventId: string;
  readAt?: string | null;
  createdAt: string;
}

export interface NotificationPageResponse {
  items: NotificationItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  unreadCount: number;
}

export type AccountStatus = "PENDING_VERIFICATION" | "ACTIVE" | "DEACTIVATED" | "SUSPENDED";

export type UserRole = "BUYER" | "ARTIST" | "CURATOR" | "INSTITUTION_REP" | "ADMIN";

export interface UserProfile {
  id: string;
  email: string;
  phoneNumber?: string | null;
  firstName: string;
  lastName: string;
  bio?: string | null;
  emailVerified: boolean;
  phoneVerified: boolean;
  accountStatus: AccountStatus;
  roles: UserRole[];
}

export interface RegisterRequest {
  firstName: string;
  lastName: string;
  email: string;
  phoneNumber: string;
  password: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface TokenRequest {
  token: string;
}

export interface EmailResendRequest {
  email: string;
}

export interface SmsSendRequest {
  phoneNumber: string;
}

export interface SmsVerifyRequest {
  phoneNumber: string;
  code: string;
}

export interface CommissionRateItem {
  category: string;
  startingPriceEtb: number;
  unit?: string | null;
  turnaroundEstimate?: string | null;
  notes?: string | null;
}

export type ProfileVisibility = "PUBLIC" | "PRIVATE";

export interface ArtistPublicProfile {
  artistId: string;
  displayName: string;
  headline?: string | null;
  primaryMedium?: string | null;
  bio?: string | null;
  location?: string | null;
  websiteUrl?: string | null;
  socialLinks: string[];
  portfolioUrls: string[];
  verifiedArtist: boolean;
  openForCommissions: boolean;
  startingCommissionEtb?: number | null;
  commissionRatesNote?: string | null;
  commissionRates: CommissionRateItem[];
  commissionRatesDisclaimer?: string | null;
  visibility?: ProfileVisibility;
  averageRating?: number | null;
  updatedAt?: string | null;
}

export interface UpdateArtistProfileRequest {
  displayName?: string;
  headline?: string;
  bio?: string;
  location?: string;
  primaryMedium?: string;
  websiteUrl?: string;
  socialLinks?: string[];
  portfolioUrls?: string[];
  openForCommissions?: boolean;
  startingCommissionEtb?: number;
  clearStartingCommission?: boolean;
  commissionRatesNote?: string;
  commissionRates?: CommissionRateItem[];
  visibility?: ProfileVisibility;
}

export interface ForgotPasswordRequest {
  email: string;
}

export interface ResetPasswordRequest {
  token: string;
  newPassword: string;
}

export type DiscoverySearchContentType = "ARTWORK" | "ARTIST" | "INSTITUTION" | "EXHIBITION";

export type DiscoverySearchSort =
  | "RELEVANCE"
  | "NEWEST"
  | "OLDEST"
  | "PRICE_ASC"
  | "PRICE_DESC"
  | "CATEGORY_ASC";

export interface DiscoverySearchItem {
  contentType: DiscoverySearchContentType;
  id: string;
  title: string;
  subtitle?: string | null;
  snippet?: string | null;
  imageUrl?: string | null;
  location?: string | null;
  medium?: string | null;
  category?: string | null;
  priceEtb?: number | null;
  institutionType?: string | null;
  verificationStatus?: string | null;
  updatedAt?: string | null;
}

export interface DiscoverySearchPageResponse {
  items: DiscoverySearchItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface PublicArtworkDetail extends ArtistArtwork {
  artistId: string;
  artistName: string;
  priceEtb: number;
  status: "Available" | "Reserved" | "Sold" | "In auction" | "Exhibited";
  category?: string | null;
  authenticityConfirmed: boolean;
  authenticityDeclarationSource?: string | null;
  portfolioVisibility?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface ArtworkInquiryRequest {
  artistId: string;
  artworkId?: string | null;
  message: string;
}

export interface CreateCommissionRequest {
  artistId: string;
  brief: string;
  budgetEtb: number;
  targetDate?: string;
}

export type CommissionStatus =
  | "REQUESTED"
  | "PROPOSED"
  | "AGREED"
  | "IN_PROGRESS"
  | "CANCELLATION_REQUESTED"
  | "AWAITING_BUYER_CONFIRMATION"
  | "COMPLETED"
  | "CANCELLED";

export interface CommissionResponse {
  id: string;
  buyerId: string;
  artistId: string;
  brief: string;
  budgetEtb: number;
  targetDate?: string | null;
  status: CommissionStatus;
  proposedPriceEtb?: number | null;
  createdAt: string;
  updatedAt: string;
}

export interface ReserveArtworkRequest {
  buyerId: string;
  reason: string;
}

export interface ArtworkReservationResponse {
  id: string;
  artworkId: string;
  buyerId: string;
  actorId: string;
  reason: string;
  status: string;
  createdAt: string;
  releasedAt?: string | null;
  releaseReason?: string | null;
}

export type AuctionStatus =
  | "PENDING_REVIEW"
  | "APPROVED"
  | "REJECTED"
  | "SCHEDULED"
  | "ACTIVE"
  | "CLOSED"
  | "CANCELLED";

export type BidStatus = "ACTIVE" | "WITHDRAWN";

export interface AuctionResponse {
  id: string;
  artworkId: string;
  artistId: string;
  startingPrice: number;
  reservePrice?: number | null;
  buyNowPrice?: number | null;
  bidIncrement: number;
  startsAt: string;
  endsAt: string;
  status: AuctionStatus;
  createdAt: string;
  updatedAt: string;
}

export interface PublicBidResponse {
  id: string;
  amount: number;
  createdAt: string;
  status: BidStatus;
}

export interface BidResponse {
  id: string;
  auctionId: string;
  amount: number;
  createdAt: string;
  replayed: boolean;
}

export interface BuyNowResponse {
  auctionId: string;
  artworkId: string;
  buyerId: string;
  amount: number;
  outcome: string;
  closedAt: string;
  replayed: boolean;
}

export interface ConversationSummary {
  id: string;
  participantIds: string[];
  artworkId?: string | null;
  lastMessagePreview?: string | null;
  lastMessageAt?: string | null;
}

export interface MessageResponse {
  id: string;
  conversationId: string;
  senderId: string;
  content: string;
  createdAt: string;
}

export interface BlockedUserResponse {
  userId: string;
  blockedAt: string;
}

export interface NotificationPreferenceItem {
  category: NotificationCategory;
  inAppEnabled: boolean;
  emailEnabled: boolean;
  essential: boolean;
}

export interface NotificationPreferencesResponse {
  categories: NotificationPreferenceItem[];
}

export interface DiscoveryPreferencesResponse {
  preferredCategories: string[];
  preferredMediums: string[];
}

export type CommissionAction =
  | "PROPOSE_TERMS"
  | "ACCEPT"
  | "UPDATE_PROGRESS"
  | "REQUEST_CANCELLATION"
  | "ACCEPT_CANCELLATION"
  | "REJECT_CANCELLATION"
  | "MARK_COMPLETED"
  | "CONFIRM_COMPLETION";

export interface CommissionHistoryItem {
  id: string;
  actorId: string;
  eventType: string;
  previousStatus?: string | null;
  newStatus?: string | null;
  note?: string | null;
  createdAt: string;
}

export interface CommissionDetailResponse {
  commission: CommissionResponse;
  history: CommissionHistoryItem[];
}

export type ModerationAction =
  | "NO_ACTION"
  | "RESTRICT_ARTWORK"
  | "HIDE_MESSAGE"
  | "SUSPEND_ACCOUNT"
  | "CANCEL_AUCTION";

export interface ModeratorReportResponse {
  id: string;
  reporterId: string;
  targetType: string;
  targetId: string;
  category: string;
  explanation: string;
  status: string;
  createdAt: string;
  updatedAt: string;
  decisionModeratorId?: string | null;
  decisionAction?: ModerationAction | null;
  decisionReason?: string | null;
  decidedAt?: string | null;
}
