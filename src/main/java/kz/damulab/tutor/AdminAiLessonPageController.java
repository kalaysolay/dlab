package kz.damulab.tutor;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Список уроков ИИ для администратора. Ученики видят их без предварительной проверки, поэтому нужен быстрый
 * способ прочитать и убрать неудачный. Заодно список показывает, каких уроков не хватает в каталоге.
 */
@Controller
public class AdminAiLessonPageController {

    private final TutorService tutor;

    public AdminAiLessonPageController(TutorService tutor) {
        this.tutor = tutor;
    }

    @GetMapping("/admin/ai-lessons")
    String list(Model model) {
        model.addAttribute("activeAdminNav", "ai-lessons");
        model.addAttribute("lessons", tutor.latestLessons());
        return "admin/ai-lessons";
    }

    @PostMapping("/admin/ai-lessons/{id}/delete")
    String delete(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        tutor.deleteLesson(id);
        redirectAttributes.addFlashAttribute("successMessage", "Урок удалён");
        return "redirect:/admin/ai-lessons";
    }
}
