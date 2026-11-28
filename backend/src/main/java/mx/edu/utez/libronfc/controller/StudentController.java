package mx.edu.utez.libronfc.controller;

import mx.edu.utez.libronfc.dto.StudentDto;
import mx.edu.utez.libronfc.dto.StudentInput;
import mx.edu.utez.libronfc.dto.StudentUpdateInput;
import mx.edu.utez.libronfc.service.StudentService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/students")
public class StudentController {
    private final StudentService students;

    public StudentController(StudentService students) {
        this.students = students;
    }

    @GetMapping
    public List<StudentDto> list(@RequestParam(required = false) String query) {
        return students.list(query);
    }

    @GetMapping("/{matricula}")
    public StudentDto get(@PathVariable String matricula) {
        return students.get(matricula);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StudentDto create(@RequestBody StudentInput input) {
        return students.create(input);
    }

    @PutMapping("/{matricula}")
    public StudentDto update(@PathVariable String matricula, @RequestBody StudentUpdateInput input) {
        return students.update(matricula, input);
    }

    @DeleteMapping("/{matricula}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@PathVariable String matricula) {
        students.deactivate(matricula);
    }
}
