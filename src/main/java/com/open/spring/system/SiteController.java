package com.open.spring.system;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.open.spring.mvc.person.Person;
import com.open.spring.mvc.person.PersonJpaRepository;
import com.open.spring.system.kit.KitCatalog;
import com.open.spring.system.kit.KitFeatures;

/**
 * The public pages that introduce the backend, with the same look as the OCS-Kit-Flask backend:
 *
 *   GET / or /home   Home: what the backend is, the organization and kit, what is switched on, your tools, the API
 *   GET /help        Q&amp;A: how to use every feature
 *   GET /changelog   what changed in each release (src/main/resources/CHANGELOG.md)
 *
 * All three are open to anyone, like their Flask counterparts; what a signed-in person may open is listed for them.
 */
@Controller
public class SiteController {

    /** A link on the Home page: a page this person may open. */
    public record Tool(String label, String href) { }

    /** One category of features that are on, e.g. General: Calendar, Analytics. */
    public record FeatureGroup(String category, List<String> features) { }

    private final KitFeatures kit;
    private final PersonJpaRepository people;
    private final Environment environment;

    public SiteController(KitFeatures kit, PersonJpaRepository people, Environment environment) {
        this.kit = kit;
        this.people = people;
        this.environment = environment;
    }

    /** Also shown at / (MvcConfig forwards there). */
    @GetMapping("/home")
    public String home(Model model, Authentication auth) {
        common(model, auth);
        model.addAttribute("featureGroups", featureGroups());
        model.addAttribute("tools", tools(auth));
        return "index";
    }

    @GetMapping("/help")
    public String help(Model model, Authentication auth) {
        common(model, auth);
        return "help";
    }

    @GetMapping("/changelog")
    public String changelog(Model model, Authentication auth) {
        common(model, auth);
        ClassPathResource file = new ClassPathResource("CHANGELOG.md");
        if (!file.exists()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        try (InputStream in = file.getInputStream()) {
            ChangelogRenderer.Page page = ChangelogRenderer.render(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            model.addAttribute("introduction", page.introduction());
            model.addAttribute("sections", page.sections());
            model.addAttribute("days", page.days());
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return "changelog";
    }

    /** What every one of these pages shows: organization, kit, role labels, who is signed in, the API's address. */
    private void common(Model model, Authentication auth) {
        model.addAttribute("orgName", environment.getProperty("kit.school-name", ""));
        model.addAttribute("kitName", kit.kitName());
        model.addAttribute("kitId", kit.getKit());
        model.addAttribute("customized", kit.isCustomized());
        model.addAttribute("degraded", kit.isDegraded());
        model.addAttribute("enabled", kit.getEnabled());
        model.addAttribute("featureCount", kit.getEnabled().size());
        model.addAttribute("adminLabel", kit.roleLabel("admin"));
        model.addAttribute("staffLabel", kit.roleLabel("staff"));
        model.addAttribute("memberLabel", kit.roleLabel("member"));
        String signup = kit.roleKit().signupRole();
        model.addAttribute("signupLabel", kit.roleLabel(signup == null ? "member" : signup));
        model.addAttribute("apiBase", ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString());

        boolean signedIn = auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName());
        model.addAttribute("signedIn", signedIn);
        if (signedIn) {
            Person person = people.findByUid(auth.getName());
            model.addAttribute("userName", person != null && person.getName() != null ? person.getName() : auth.getName());
            model.addAttribute("userRole", roleLabel(authorities(auth)));
        }
    }

    /** The features that are on, grouped by category in catalog order. */
    private List<FeatureGroup> featureGroups() {
        KitCatalog catalog = kit.catalog();
        List<FeatureGroup> groups = new ArrayList<>();
        for (KitCatalog.Category category : catalog.categories().values()) {
            List<String> names = catalog.features().values().stream()
                    .filter(f -> category.id().equals(f.category()) && kit.isEnabled(f.id()))
                    .map(KitCatalog.Feature::name)
                    .toList();
            if (!names.isEmpty()) {
                groups.add(new FeatureGroup(category.name(), names));
            }
        }
        return groups;
    }

    /** Admin pages this person may open, among those whose feature is on. */
    private List<Tool> tools(Authentication auth) {
        Set<String> roles = authorities(auth);
        boolean admin = roles.contains("ROLE_ADMIN");
        boolean staff = admin || roles.contains("ROLE_TEACHER");
        if (roles.isEmpty()) {
            return List.of();
        }
        Map<String, String> links = new LinkedHashMap<>();
        links.put("People", "/mvc/person/read");
        links.put("Groups", "/mvc/groups/group-tracker");
        if (staff) {
            links.put("Assignment tracker", "/mvc/assignments/tracker");
            links.put("Gradebook", "/mvc/synergy/gradebook");
        }
        if (admin) {
            links.put("Calendar view", "/mvc/calendar/events");
            links.put("Hall pass approvals", "/admin/approval-requests");
            links.put("Certificates", "/mvc/certificates");
            links.put("Quests", "/mvc/quests");
            links.put("Database backups", "/api/imports/backups");
            links.put("Kit and features (JSON)", "/api/kit/admin");
        }
        List<Tool> tools = new ArrayList<>();
        links.forEach((label, href) -> {
            if (kit.pathEnabled(href)) {
                tools.add(new Tool(label, href));
            }
        });
        return tools;
    }

    private String roleLabel(Set<String> roles) {
        if (roles.contains("ROLE_ADMIN")) return kit.roleLabel("admin");
        if (roles.contains("ROLE_TEACHER")) return kit.roleLabel("staff");
        return kit.roleLabel("member");
    }

    private static Set<String> authorities(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return Set.of();
        }
        return auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
    }
}
