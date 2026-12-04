package com.jalsetu.cleanup;

import com.jalsetu.auth.SecurityUtils;
import com.jalsetu.auth.User;
import com.jalsetu.auth.UserRepository;
import com.jalsetu.common.Enums.RoleName;
import com.jalsetu.common.*;
import com.jalsetu.report.FileStorageService;
import com.jalsetu.common.Enums.EntityType;
import com.jalsetu.report.StatusHistory;
import com.jalsetu.report.StatusHistoryRepository;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.time.Instant;
import java.util.*;

@RestController @RequestMapping("/api/cleanup-contributions") @RequiredArgsConstructor
public class CleanupContributionController {
 private final CleanupContributionRepository contributions;
 private final CleanupEvidenceRepository evidence;
 private final RewardTransactionRepository rewards;
 private final SecurityUtils security;
 private final UserRepository users;
 private final FileStorageService storage;
 private final com.jalsetu.notification.NotificationService notifications;
 private final StatusHistoryRepository history;

 public record ReviewRequest(@NotBlank @Pattern(regexp="APPROVED|REJECTED") String status, @Size(max=1000) String reviewNotes) {}
 public enum CleanupCategory { PLASTIC_WASTE, MIXED_GARBAGE, ORGANIC_DEBRIS, FLOATING_WASTE, OTHER }
 public record CreateRequest(@NotBlank @Size(min=10,max=2000) String description, @NotNull CleanupCategory category, @NotBlank @Size(max=255) String locationText,
   @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude, @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude) {}

 @PostMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @PreAuthorize("hasRole('CITIZEN')")
 @Transactional public ResponseEntity<ApiResponse<Map<String,Object>>> submit(@RequestPart("contribution") @jakarta.validation.Valid CreateRequest req,
   @RequestPart("beforePhotos") List<MultipartFile> before, @RequestPart("afterPhotos") List<MultipartFile> after,
   @RequestPart(value="video",required=false) MultipartFile video) {
  if(before==null||before.isEmpty()||after==null||after.isEmpty()) throw new BadRequestException("Before and after photos are required");
  if(before.size()>5||after.size()>5) throw new BadRequestException("Upload up to five before and five after photos");
  if (containsHazardousMaterial(req.description()) || !matchesSubmittedCategory(req)) {
   throw new BadRequestException("Hazardous materials cannot enter the community cleanup workflow. Submit this as a pollution report so Authority can route it to trained personnel.");
  }
  User citizen=security.getCurrentUser();
  User officer=null;
  var officers=users.findByRoleNameAndActiveTrue(RoleName.FIELD_OFFICER);
  officer=officers.stream().filter(u -> !u.getId().equals(citizen.getId()))
   .min(Comparator.comparingLong((User u)->contributions.countByAssignedOfficerIdAndStatus(u.getId(),"PENDING"))
    .thenComparing(User::getId)).orElse(null);
  CleanupContribution c=contributions.save(CleanupContribution.builder().citizen(citizen).assignedOfficer(officer).description(req.description().trim()).locationText(req.locationText().trim()).latitude(req.latitude()).longitude(req.longitude()).build());
  recordHistory(c,null,"PENDING",citizen,"Contribution submitted");
  recordHistory(c,"PENDING","PENDING",citizen,officer==null?"Awaiting field officer assignment":"Assigned to "+officer.getFullName());
  saveEvidence(c,citizen,"BEFORE",before); saveEvidence(c,citizen,"AFTER",after);
  if(video!=null&&!video.isEmpty()) saveEvidence(c,citizen,"VIDEO",List.of(video));
  if(officer!=null) notifications.notifyUser(officer,"Cleanup contribution assigned","Contribution #"+c.getId()+" is ready for your field verification.",com.jalsetu.common.Enums.NotificationType.CLEANUP_REVIEWED,"CLEANUP",c.getId());
  notifications.notifyAdmins(officer==null?"Cleanup contribution needs assignment":"Cleanup contribution submitted",
   officer==null?"Contribution #"+c.getId()+" has no active field officer assigned.":"Contribution #"+c.getId()+" is awaiting field verification.",
   com.jalsetu.common.Enums.NotificationType.CLEANUP_REVIEWED,"CLEANUP",c.getId());
  return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Cleanup contribution submitted",response(c)));
 }

 @GetMapping @PreAuthorize("hasAnyRole('CITIZEN','FIELD_OFFICER','ADMIN')") @Transactional(readOnly=true)
 public ResponseEntity<ApiResponse<List<Map<String,Object>>>> list(){
  User me=security.getCurrentUser(); var rows=security.hasRole(com.jalsetu.common.Enums.RoleName.CITIZEN)?contributions.findByCitizenIdOrderByCreatedAtDesc(me.getId()):security.hasRole(com.jalsetu.common.Enums.RoleName.FIELD_OFFICER)?contributions.findByAssignedOfficerIdOrderByCreatedAtDesc(me.getId()):contributions.findAll();
  return ResponseEntity.ok(ApiResponse.ok(rows.stream().map(this::response).toList()));
 }

 public record AssignmentRequest(@NotNull Long officerId) {}

 @PatchMapping("/{id}/assignment") @PreAuthorize("hasRole('ADMIN')") @Transactional
 public ResponseEntity<ApiResponse<Map<String,Object>>> assign(@PathVariable Long id,@jakarta.validation.Valid @RequestBody AssignmentRequest req){
  CleanupContribution c=contributions.findByIdForUpdate(id).orElseThrow(()->new ResourceNotFoundException("Cleanup contribution not found"));
  if(!"PENDING".equals(c.getStatus())) throw new ConflictException("Only pending contributions can be assigned.");
  User officer=users.findByRoleNameAndActiveTrue(RoleName.FIELD_OFFICER).stream().filter(u->u.getId().equals(req.officerId())).findFirst().orElseThrow(()->new BadRequestException("Assigned user must be an active field officer"));
  if(officer.getId().equals(c.getCitizen().getId())) throw new ForbiddenException("A contributor cannot review their own cleanup.");
  c.setAssignedOfficer(officer);
  recordHistory(c,c.getStatus(),c.getStatus(),security.getCurrentUser(),"Assigned to "+officer.getFullName());
  notifications.notifyUser(officer,"Cleanup contribution assigned","Contribution #"+c.getId()+" is ready for your field verification.",com.jalsetu.common.Enums.NotificationType.CLEANUP_REVIEWED,"CLEANUP",c.getId());
  return ResponseEntity.ok(ApiResponse.ok("Cleanup contribution assigned",response(c)));
 }

 @PatchMapping("/{id}/review") @PreAuthorize("hasAnyRole('FIELD_OFFICER','ADMIN')") @Transactional
 public ResponseEntity<ApiResponse<Map<String,Object>>> review(@PathVariable Long id,@jakarta.validation.Valid @RequestBody ReviewRequest req){
  CleanupContribution c=contributions.findByIdForUpdate(id).orElseThrow(()->new ResourceNotFoundException("Cleanup contribution not found"));
  User reviewer=security.getCurrentUser();
  if(c.getCitizen().getId().equals(reviewer.getId())) throw new ForbiddenException("You cannot review your own cleanup contribution.");
  if(security.hasRole(com.jalsetu.common.Enums.RoleName.FIELD_OFFICER) && (c.getAssignedOfficer()==null || !c.getAssignedOfficer().getId().equals(reviewer.getId()))) throw new ForbiddenException("Only the assigned field officer may review this contribution.");
  if(!"PENDING".equals(c.getStatus())) throw new ConflictException("Contribution has already been reviewed.");
  if("REJECTED".equals(req.status()) && (req.reviewNotes()==null || req.reviewNotes().isBlank())) throw new BadRequestException("A rejection reason is required.");
  c.setStatus(req.status()); c.setReviewedBy(reviewer); c.setReviewedAt(Instant.now()); c.setReviewNotes(req.reviewNotes()==null?null:req.reviewNotes().trim());
  recordHistory(c,"PENDING",req.status(),reviewer,c.getReviewNotes());
  if("APPROVED".equals(req.status())) {
   int credits=100; c.setCreditsAwarded(credits);
   // Unique contribution_id in the ledger is a second idempotency barrier against duplicate credits.
   rewards.save(RewardTransaction.builder().citizen(c.getCitizen()).contribution(c).credits(credits).description("Verified cleanup contribution #"+c.getId()).build());
   recordHistory(c,"APPROVED","APPROVED",reviewer,credits+" reward credits issued");
  }
  notifications.notifyUser(c.getCitizen(),"Cleanup contribution "+c.getStatus().toLowerCase(),"Contribution #"+c.getId()+" was "+c.getStatus().toLowerCase()+"."+(c.getReviewNotes()==null?"":" "+c.getReviewNotes()),com.jalsetu.common.Enums.NotificationType.CLEANUP_REVIEWED,"CLEANUP",c.getId());
  if("APPROVED".equals(req.status())) notifications.notifyUser(c.getCitizen(),"Reward credits added",creditsFor(c)+" credits were added for verified contribution #"+c.getId()+".",com.jalsetu.common.Enums.NotificationType.REWARD_CREDITED,"CLEANUP",c.getId());
  return ResponseEntity.ok(ApiResponse.ok("Cleanup contribution reviewed",response(c)));
 }

 @GetMapping("/rewards/history") @PreAuthorize("hasRole('CITIZEN')") @Transactional(readOnly=true)
 public ResponseEntity<ApiResponse<List<Map<String,Object>>>> history(){return ResponseEntity.ok(ApiResponse.ok(rewards.findByCitizenIdOrderByCreatedAtDesc(security.getCurrentUser().getId()).stream().map(t->{Map<String,Object> m=new LinkedHashMap<>();m.put("id",t.getId());m.put("contributionId",t.getContribution().getId());m.put("credits",t.getCredits());m.put("description",t.getDescription());m.put("createdAt",t.getCreatedAt());return m;}).toList()));}

 @GetMapping("/{id}/history") @PreAuthorize("hasAnyRole('CITIZEN','FIELD_OFFICER','ADMIN')") @Transactional(readOnly=true)
 public ResponseEntity<ApiResponse<List<Map<String,Object>>>> contributionHistory(@PathVariable Long id){
  CleanupContribution c=contributions.findById(id).orElseThrow(()->new ResourceNotFoundException("Cleanup contribution not found"));
  User me=security.getCurrentUser();
  if(security.hasRole(RoleName.CITIZEN)&&!c.getCitizen().getId().equals(me.getId())) throw new ForbiddenException("You can only view your own cleanup history.");
  if(security.hasRole(RoleName.FIELD_OFFICER)&&(c.getAssignedOfficer()==null||!c.getAssignedOfficer().getId().equals(me.getId()))) throw new ForbiddenException("You can only view cleanup history assigned to you.");
  List<Map<String,Object>> rows=history.findByEntityTypeAndEntityIdOrderByCreatedAtAsc(EntityType.CLEANUP,id).stream().map(h->{Map<String,Object> row=new LinkedHashMap<>();row.put("id",h.getId());row.put("fromStatus",h.getFromStatus());row.put("toStatus",h.getToStatus());row.put("changedByName",h.getChangedBy()==null?null:h.getChangedBy().getFullName());row.put("remarks",h.getRemarks());row.put("createdAt",h.getCreatedAt());return row;}).toList();
  return ResponseEntity.ok(ApiResponse.ok(rows));
 }

 private void saveEvidence(CleanupContribution c,User u,String stage,List<MultipartFile> files){
  for(MultipartFile f:files){var sf="VIDEO".equals(stage)?storage.storeVideo(f):storage.storeImage(f); evidence.save(CleanupEvidence.builder().contribution(c).uploadedBy(u).stage(stage).fileName(sf.fileName()).originalFileName(sf.originalFileName()).contentType(sf.contentType()).fileSize(sf.fileSize()).storagePath(sf.storagePath()).build());}
 }
 private int creditsFor(CleanupContribution c){return c.getCreditsAwarded();}
 private boolean containsHazardousMaterial(String description) {
  if (description == null) return false;
  String normalized = description.toLowerCase(Locale.ROOT);
  return List.of("chemical", "pesticide", "solvent", "acid", "alkali", "toxic", "oil spill", "fuel", "petrol", "diesel", "asbestos", "syringe", "medical waste", "biohazard", "battery", "e-waste", "electronic waste", "paint thinner", "industrial waste", "unknown liquid")
   .stream().anyMatch(normalized::contains);
 }
 private boolean matchesSubmittedCategory(CreateRequest request) {
  var matcher = java.util.regex.Pattern.compile("^\\[Cleanup details: category=([A-Z_]+);").matcher(request.description());
  return !matcher.find() || matcher.group(1).equals(request.category().name());
 }
 private void recordHistory(CleanupContribution c,String from,String to,User changedBy,String remarks){history.save(StatusHistory.builder().entityType(EntityType.CLEANUP).entityId(c.getId()).fromStatus(from).toStatus(to).changedBy(changedBy).remarks(remarks).createdAt(Instant.now()).build());}
 private Map<String,Object> response(CleanupContribution c){var m=new LinkedHashMap<String,Object>();m.put("id",c.getId());m.put("citizenId",c.getCitizen().getId());m.put("citizenName",c.getCitizen().getFullName());m.put("assignedOfficerId",c.getAssignedOfficer()==null?null:c.getAssignedOfficer().getId());m.put("assignedOfficerName",c.getAssignedOfficer()==null?null:c.getAssignedOfficer().getFullName());m.put("reviewedById",c.getReviewedBy()==null?null:c.getReviewedBy().getId());m.put("reviewedByName",c.getReviewedBy()==null?null:c.getReviewedBy().getFullName());m.put("reviewedAt",c.getReviewedAt());m.put("description",c.getDescription());m.put("locationText",c.getLocationText());m.put("latitude",c.getLatitude());m.put("longitude",c.getLongitude());m.put("status",c.getStatus());m.put("reviewNotes",c.getReviewNotes());m.put("creditsAwarded",c.getCreditsAwarded());m.put("createdAt",c.getCreatedAt());m.put("evidence",evidence.findByContributionIdOrderByCreatedAtAsc(c.getId()).stream().map(e->{var x=new LinkedHashMap<String,Object>();x.put("id",e.getId());x.put("stage",e.getStage());x.put("fileName",e.getFileName());x.put("contentType",e.getContentType());x.put("url","/api/files/"+e.getFileName());return x;}).toList());return m;}
}
