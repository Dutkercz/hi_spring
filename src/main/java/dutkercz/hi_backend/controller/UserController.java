package dutkercz.hi_backend.controller;

import dutkercz.hi_backend.dto.RecoveryPwDto;
import dutkercz.hi_backend.dto.TeamMemberResponseDto;
import dutkercz.hi_backend.dto.TeamMemberUpdateDto;
import dutkercz.hi_backend.dto.UserRequestDto;
import dutkercz.hi_backend.dto.UserResponseDto;
import dutkercz.hi_backend.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.NoSuchAlgorithmException;
import java.util.List;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponseDto> registerUser(@RequestBody @Valid UserRequestDto requestDto,
                                                        UriComponentsBuilder builder) {
        var responseDto = userService.registerUser(requestDto);
        URI uri = builder.path("/api/v1/users/{id}").buildAndExpand(responseDto.id()).toUri();
        return ResponseEntity.created(uri).body(responseDto);
    }

    @PostMapping("/updaload-img")
    public ResponseEntity<Void> uploadUserImage(@AuthenticationPrincipal String username ,
                                                @RequestParam MultipartFile file){
        userService.addUserPhoto(username, file);
        return ResponseEntity.ok().build();
    }


    @GetMapping()
    public ResponseEntity<UserResponseDto> getUser(@AuthenticationPrincipal String username) {
        return ResponseEntity.ok(userService.getUser(username));
    }

    @GetMapping("/team")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<TeamMemberResponseDto>> listTeam() {
        return ResponseEntity.ok(userService.listTeam());
    }

    @PutMapping("/team/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<TeamMemberResponseDto> updateTeamMember(@PathVariable Long id, Authentication authentication,
                                                  @RequestBody @Valid TeamMemberUpdateDto request) {
        return ResponseEntity.ok(userService.updateTeamMember(id, authentication.getName(), request));
    }

    @DeleteMapping("/team/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteTeamMember(@PathVariable Long id, Authentication authentication) {
        userService.deleteTeamMember(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/team/{id}/photo")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Resource> getTeamMemberPhoto(@PathVariable Long id) throws IOException {
        return photoResponse(userService.loadTeamMemberPhoto(id));
    }

    @GetMapping("/download-img")
    public ResponseEntity<Resource> getUserImg(@AuthenticationPrincipal String username) throws IOException {
        return photoResponse(userService.loadUserImg(username));
    }

    private ResponseEntity<Resource> photoResponse(Path path) throws IOException {
        if (path == null) {
            return ResponseEntity.notFound().build();
        }
        Resource resource = new UrlResource(path.toUri());
        if (!resource.exists() || !resource.isReadable()) {
            return ResponseEntity.notFound().build();
        }
        var contentType = Files.probeContentType(path);

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(contentType == null ?
                             MediaType.APPLICATION_OCTET_STREAM
                             :
                             MediaType.parseMediaType(contentType))
                .body(resource);
    }

    @PostMapping("/recovery-pw/{email}")
    public ResponseEntity<Void> sendRecoveryPwEmail(@PathVariable String email) throws NoSuchAlgorithmException {
        userService.sendRecoveryPwMail(email);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/recovery-pw")
    public ResponseEntity<Void> recoveryPwRedefine(@RequestBody @Valid RecoveryPwDto request)
            throws NoSuchAlgorithmException {
        userService.recoveryPw(request);
        return ResponseEntity.ok().build();
    }
}
