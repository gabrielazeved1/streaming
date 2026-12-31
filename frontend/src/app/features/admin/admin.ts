import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-admin',
  imports: [RouterLink],
  template: `
    <main class="flex min-h-screen flex-col items-center justify-center gap-6 bg-zinc-950 px-6 text-center text-zinc-100">
      <h1 class="text-3xl font-semibold">Área administrativa — em construção</h1>
      <p class="max-w-md text-zinc-400">O cadastro de filmes e o envio de vídeos chegam nas próximas fases.</p>
      <a routerLink="/" class="text-amber-300 hover:underline">Voltar ao início</a>
    </main>
  `,
})
export class Admin {}
