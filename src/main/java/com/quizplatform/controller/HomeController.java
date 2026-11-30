package com.quizplatform.controller;
import com.quizplatform.dao.*; import com.quizplatform.model.*; import com.quizplatform.service.*; import com.quizplatform.util.SessionAuth; import jakarta.servlet.http.*; import org.springframework.stereotype.Controller; import org.springframework.ui.Model; import org.springframework.web.bind.annotation.*; import java.util.*;
/** Handles browser requests and prepares data for the quiz platform's page templates. */
@Controller public class HomeController {
 private static final int MAX_QUIZ_TITLE_LENGTH=180;
 private static final int MAX_OPTION_LENGTH=500;
 private static final int MAX_TEXT_BYTES=65_535;
 private final AuthService auth;private final UserDao users;private final QuizDao quizzes;private final QuestionDao questions;private final AttemptDao attempts;private final QuizService quizService;
 public HomeController(AuthService a,UserDao u,QuizDao q,QuestionDao qs,AttemptDao at,QuizService service){auth=a;users=u;quizzes=q;questions=qs;attempts=at;quizService=service;}
 @GetMapping("/") public String home(Model m,HttpSession s){SessionAuth.addUser(m,s);m.addAttribute("quizzes",quizService.available());return "home";}
 @GetMapping("/register") public String register(){return "register";}
 @PostMapping("/register") public String register(@RequestParam String name,@RequestParam String email,@RequestParam String password,@RequestParam String role,Model m){try{auth.register(name,email,password,role);return "redirect:/login?registered";}catch(IllegalArgumentException e){m.addAttribute("error",e.getMessage());return "register";}}
 @GetMapping("/login") public String login(){return "login";}
 @PostMapping("/login") public String login(@RequestParam String email,@RequestParam String password,HttpServletRequest request,Model m){try{User user=auth.login(email,password);request.changeSessionId();request.getSession().setAttribute("user",user);return "redirect:/dashboard";}catch(IllegalArgumentException e){m.addAttribute("error",e.getMessage());return "login";}}
 @PostMapping("/logout") public String logout(HttpSession s){s.invalidate();return "redirect:/";}
 /** Selects a dashboard by account subtype and adds the matching user/quiz data. */
 @GetMapping("/dashboard") public String dashboard(HttpSession s,Model m){User u=SessionAuth.user(s);if(u==null)return "redirect:/login";m.addAttribute("currentUser",u);if(u instanceof Admin){m.addAttribute("users",users.findAll());m.addAttribute("quizzes",quizzes.all());m.addAttribute("reports",attempts.report());return "admin";}if(u instanceof QuizCreator){m.addAttribute("quizzes",quizzes.byCreator(u.getId()));m.addAttribute("reports",attempts.forCreator(u.getId()));return "creator";}m.addAttribute("quizzes",quizService.available());m.addAttribute("attempts",attempts.byParticipant(u.getId()));return "participant";}
 @GetMapping("/quizzes") public String quizList(HttpSession s,Model m){if(SessionAuth.user(s)==null)return "redirect:/login";m.addAttribute("currentUser",SessionAuth.user(s));m.addAttribute("quizzes",quizService.available());return "quizzes";}
 @GetMapping("/creator/quizzes/new") public String createQuiz(HttpSession s,Model m){SessionAuth.require(s,"CREATOR");SessionAuth.addUser(m,s);return "quiz-form";}
 /** Validates a creator's quiz details, creates the quiz, and opens question management. */
 @PostMapping("/creator/quizzes") public String saveQuiz(@RequestParam(required=false)String title,@RequestParam(required=false)String description,@RequestParam(defaultValue="20")int durationMinutes,HttpSession s,Model m){
  User user=SessionAuth.require(s,"CREATOR");
  String cleanTitle=title==null?"":title.trim();
  String cleanDescription=description==null?"":description.trim();
  if(cleanTitle.isEmpty()||cleanTitle.codePointCount(0,cleanTitle.length())>MAX_QUIZ_TITLE_LENGTH||durationMinutes<1||durationMinutes>180||cleanDescription.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>MAX_TEXT_BYTES){
   m.addAttribute("error","Enter a title of at most 180 characters, a description under 65,536 UTF-8 bytes, and a duration between 1 and 180 minutes.");
   m.addAttribute("currentUser",user);
   return "quiz-form";
  }
  long quizId=quizzes.create(user.getId(),cleanTitle,cleanDescription,durationMinutes);
  return "redirect:/creator/quizzes/"+quizId+"/questions";
 }
 @GetMapping("/creator/quizzes/{id}/questions") public String manageQuestions(@PathVariable long id,HttpSession s,Model m){User u=SessionAuth.require(s,"CREATOR");Quiz q=quizzes.find(id).orElseThrow();if(q.getCreatorId()!=u.getId())throw new SessionAuth.ForbiddenException();m.addAttribute("currentUser",u);m.addAttribute("quiz",q);m.addAttribute("questions",questions.byQuiz(id));m.addAttribute("questionsLocked",attempts.hasAnyForQuiz(id));return "questions";}
 @GetMapping("/creator/quizzes/{id}/questions/new") public String newQuestion(@PathVariable long id,HttpSession s,Model m){User u=SessionAuth.require(s,"CREATOR");Quiz q=quizzes.find(id).orElseThrow();if(q.getCreatorId()!=u.getId())throw new SessionAuth.ForbiddenException();m.addAttribute("currentUser",u);m.addAttribute("quiz",q);return "question-form";}
 /** Validates question data, then inserts a new question or updates the supplied question ID. */
 @PostMapping("/creator/quizzes/{id}/questions") public String addQuestion(@PathVariable long id,@RequestParam(required=false)Long questionId,@RequestParam(required=false)String text,@RequestParam(required=false)String optionA,@RequestParam(required=false)String optionB,@RequestParam(required=false)String optionC,@RequestParam(required=false)String optionD,@RequestParam(required=false)String correctOption,@RequestParam(defaultValue="1")int points,HttpSession s){
  User user=SessionAuth.require(s,"CREATOR");
  Quiz quiz=quizzes.find(id).orElseThrow();
  if(quiz.getCreatorId()!=user.getId())throw new SessionAuth.ForbiddenException();
  if(questionId!=null){
   Question existing=questions.find(questionId).filter(question->question.getQuizId()==id).orElseThrow();
   if(attempts.hasAnyForQuiz(id))throw new IllegalStateException("Questions cannot be edited or deleted after a quiz has any attempts.");
  }
  boolean invalidText=text==null||text.isBlank()||text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>MAX_TEXT_BYTES;
  boolean invalidOption=optionA==null||optionA.isBlank()||optionA.codePointCount(0,optionA.length())>MAX_OPTION_LENGTH
    ||optionB==null||optionB.isBlank()||optionB.codePointCount(0,optionB.length())>MAX_OPTION_LENGTH
    ||optionC==null||optionC.isBlank()||optionC.codePointCount(0,optionC.length())>MAX_OPTION_LENGTH
    ||optionD==null||optionD.isBlank()||optionD.codePointCount(0,optionD.length())>MAX_OPTION_LENGTH;
  if(invalidText||invalidOption||correctOption==null||!List.of("A","B","C","D").contains(correctOption)||points<1){
   throw new IllegalArgumentException("Enter question text under 65,536 UTF-8 bytes, four options of at most 500 characters, a correct answer, and positive points.");
  }
  if(questionId==null)questions.create(id,text.trim(),optionA.trim(),optionB.trim(),optionC.trim(),optionD.trim(),correctOption,points);
  else questions.update(questionId,id,text.trim(),optionA.trim(),optionB.trim(),optionC.trim(),optionD.trim(),correctOption,points);
  return "redirect:/creator/quizzes/"+id+"/questions";
 }
 @GetMapping("/creator/quizzes/{id}/questions/{qid}/edit") public String editQuestion(@PathVariable long id,@PathVariable long qid,HttpSession s,Model m){User u=SessionAuth.require(s,"CREATOR");Quiz q=quizzes.find(id).orElseThrow();if(q.getCreatorId()!=u.getId())throw new SessionAuth.ForbiddenException();Question question=questions.find(qid).orElseThrow();if(question.getQuizId()!=id)throw new SessionAuth.ForbiddenException();if(attempts.hasAnyForQuiz(id))throw new IllegalStateException("Questions cannot be edited or deleted after a quiz has any attempts.");m.addAttribute("currentUser",u);m.addAttribute("quiz",q);m.addAttribute("question",question);return "question-form";}
 @PostMapping("/creator/quizzes/{id}/questions/{qid}/delete") public String deleteQuestion(@PathVariable long id,@PathVariable long qid,HttpSession s){User u=SessionAuth.require(s,"CREATOR");Quiz q=quizzes.find(id).orElseThrow();if(q.getCreatorId()!=u.getId())throw new SessionAuth.ForbiddenException();Question question=questions.find(qid).orElseThrow();if(question.getQuizId()!=id)throw new SessionAuth.ForbiddenException();if(attempts.hasAnyForQuiz(id))throw new IllegalStateException("Questions cannot be edited or deleted after a quiz has any attempts.");questions.delete(qid,id);return "redirect:/creator/quizzes/"+id+"/questions";}
 /** Changes publication state, preventing a quiz with no questions from being published. */
 @PostMapping("/creator/quizzes/{id}/publish") public String publish(@PathVariable long id,@RequestParam boolean published,HttpSession s){User u=SessionAuth.require(s,"CREATOR");Quiz q=quizzes.find(id).orElseThrow();if(q.getCreatorId()!=u.getId())throw new SessionAuth.ForbiddenException();if(published&&questions.byQuiz(id).isEmpty())throw new IllegalStateException("Add at least one question before publishing.");quizzes.update(id,u.getId(),q.getTitle(),q.getDescription(),q.getDurationMinutes(),published);return "redirect:/dashboard";}
 @PostMapping("/creator/quizzes/{id}/delete") public String deleteQuiz(@PathVariable long id,HttpSession s){User u=SessionAuth.require(s,"CREATOR");quizzes.delete(id,u.getId());return "redirect:/dashboard";}
 /** Starts a participant's timed attempt and redirects to its question page. */
 @PostMapping("/quizzes/{id}/start") public String start(@PathVariable long id,HttpSession s){User u=SessionAuth.require(s,"PARTICIPANT");long attempt=quizService.start(id,u.getId());s.setAttribute("attempt-"+attempt,"active");return "redirect:/attempts/"+attempt;}
 @GetMapping("/attempts/{id}") public String take(@PathVariable long id,HttpSession s,Model m){User u=SessionAuth.require(s,"PARTICIPANT");QuizAttempt a=attempts.find(id).filter(x->x.getParticipantId()==u.getId()&&x.getStatus().equals("IN_PROGRESS")).orElseThrow(SessionAuth.ForbiddenException::new);m.addAttribute("currentUser",u);m.addAttribute("attempt",a);m.addAttribute("quiz",quizzes.find(a.getQuizId()).orElseThrow());m.addAttribute("questions",quizService.questions(a.getQuizId()));return "take-quiz";}
 /** Converts form keys such as q_12 into question IDs before asking the service to score them. */
 @PostMapping("/attempts/{id}/submit") public String submit(@PathVariable long id,@RequestParam Map<String,String> form,HttpSession s){User u=SessionAuth.require(s,"PARTICIPANT");Map<Long,String> answers=new HashMap<>();form.forEach((k,v)->{if(k.startsWith("q_"))try{answers.put(Long.parseLong(k.substring(2)),v);}catch(NumberFormatException ignored){}});quizService.submit(id,u.getId(),answers);return "redirect:/results/"+id;}
 /** Allows admins, the participant, or the quiz's creator to view the result. */
 @GetMapping("/results/{id}") public String result(@PathVariable long id,HttpSession s,Model m){User u=SessionAuth.user(s);if(u==null)return "redirect:/login";if(!u.getRole().equals("ADMIN")&&!attempts.find(id).filter(a->a.getParticipantId()==u.getId()||quizzes.find(a.getQuizId()).map(q->q.getCreatorId()==u.getId()).orElse(false)).isPresent())throw new SessionAuth.ForbiddenException();m.addAttribute("currentUser",u);m.addAttribute("attemptId",id);m.addAttribute("result",attempts.result(id));return "result";}
 /** Displays answer details only after authorization and submission-state checks. */
 @GetMapping("/results/{id}/review") public String answerReview(@PathVariable long id,HttpSession s,Model m){User u=SessionAuth.user(s);if(u==null)return "redirect:/login";QuizAttempt attempt=authorizeResultAccess(id,u);if(!"SUBMITTED".equals(attempt.getStatus()))throw new IllegalStateException("Answer review is available only after submission.");m.addAttribute("currentUser",u);m.addAttribute("attemptId",id);m.addAttribute("quizTitle",quizzes.find(attempt.getQuizId()).orElseThrow().getTitle());m.addAttribute("answerReview",quizService.reviewAnswers(id));return "answer-review";}
 private QuizAttempt authorizeResultAccess(long id,User user){
  QuizAttempt attempt=attempts.find(id).orElseThrow(()->"ADMIN".equals(user.getRole())?new NoSuchElementException():new SessionAuth.ForbiddenException());
  if("ADMIN".equals(user.getRole())||attempt.getParticipantId()==user.getId()||quizzes.find(attempt.getQuizId()).map(quiz->quiz.getCreatorId()==user.getId()).orElse(false))return attempt;
  throw new SessionAuth.ForbiddenException();
 }
 @GetMapping("/history") public String history(HttpSession s,Model m){User u=SessionAuth.require(s,"PARTICIPANT");m.addAttribute("currentUser",u);m.addAttribute("attempts",attempts.byParticipant(u.getId()));return "history";}
 @GetMapping("/admin/reports") public String reports(HttpSession s,Model m){User u=SessionAuth.require(s,"ADMIN");m.addAttribute("currentUser",u);m.addAttribute("reports",attempts.report());m.addAttribute("users",users.findAll());m.addAttribute("quizzes",quizzes.all());return "admin";}
}
