package fr.philosophes.philosopher.fork.token;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// messages reçus des autres philosophes
@RestController
@RequestMapping("/token")
@Profile("token")
public class TokenController {

    private final TokenNode node;

    public TokenController(TokenNode node) {
        this.node = node;
    }

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void request(@RequestBody RequestMessage request) {
        node.onRequest(request);
    }

    // 200 seulement une fois le jeton enregistré : vaut accusé de réception
    @PostMapping("/tokens")
    @ResponseStatus(HttpStatus.OK)
    public void token(@RequestBody TokenMessage token) {
        node.onToken(token);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public void invalid() {
        // fourchette ou philosophe inconnu, jeton mal formé
    }
}
