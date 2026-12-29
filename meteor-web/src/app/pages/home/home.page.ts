import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Icon } from '../../shared/icon';

@Component({
  selector: 'app-home',
  imports: [RouterLink, Icon],
  templateUrl: './home.page.html',
  styleUrl: './home.page.scss',
})
export class HomePage {
  protected readonly steps = [
    { icon: 'shield', title: 'Prove you own the site', text: 'Add a DNS record or a small file. Meteor only sends load to hosts you control.' },
    { icon: 'sparkles', title: 'Draft the test', text: 'Paste your OpenAPI spec and a goal, or upload a .jmx file from JMeter.' },
    { icon: 'terminal', title: 'Run it from your machine', text: 'One Docker command starts the runner. The load comes from you, so the service stays free.' },
    { icon: 'chart', title: 'Read the report', text: 'Watch latency live, then get a plain-words summary of what slowed down.' },
  ];
}
