package com.examnest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestControllerAdvice
public class ApiExceptionHandler {
 @ExceptionHandler(ResponseStatusException.class)
 public ResponseEntity<Map<String,String>> handle(ResponseStatusException e){return ResponseEntity.status(e.getStatusCode()).body(Map.of("error",e.getReason()==null?"Request failed":e.getReason()));}
 @ExceptionHandler(Exception.class)
 public ResponseEntity<Map<String,String>> other(Exception e){e.printStackTrace();return ResponseEntity.internalServerError().body(Map.of("error","Server error. Check VS Code terminal."));}
}
