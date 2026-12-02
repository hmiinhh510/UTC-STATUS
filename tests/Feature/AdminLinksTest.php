<?php
declare(strict_types=1);

namespace Tests\Feature;

use Tests\TestCase;

class AdminLinksTest extends TestCase {
    protected bool $useTransaction = false;

    public function testLinksPageRedirectsAnonymousVisitorsToLogin(): void {
        $response = $this->callEndpoint('admin/links.php');
        $headers = implode(' | ', $response['headers']);

        $this->assertTrue(
            str_contains($headers, 'Location: login.php') || $response['stdout'] === '',
            'Anonymous visitors must be redirected before the links page is rendered.'
        );
        $this->assertFalse(str_contains($response['stdout'], 'Admin Control Panel'));
    }

    public function testLinksPageBlocksStudentAccounts(): void {
        $response = $this->callEndpoint('admin/links.php', [], [], [
            'admin_id' => 42,
            'admin_role' => 'student',
        ]);
        $headers = implode(' | ', $response['headers']);

        $this->assertTrue(
            str_contains($headers, 'Location: ../index.php') || $response['stdout'] === '',
            'Student accounts must be blocked before the links page is rendered.'
        );
        $this->assertFalse(str_contains($response['stdout'], 'Admin Control Panel'));
    }

    public function testLinksPageRendersForAuthenticatedStaff(): void {
        $response = $this->callEndpoint('admin/links.php', [], [], [
            'admin_id' => 7,
            'admin_role' => 'editor',
        ]);

        $this->assertStringContainsString('Admin Control Panel', $response['stdout']);
    }

    public function testLinksPageUsesUthBrandingAndIncludesFifoAndAiLinks(): void {
        $response = $this->callEndpoint('admin/links.php', [], [], [
            'admin_id' => 7,
            'admin_role' => 'editor',
        ]);
        $html = $response['stdout'];

        $this->assertStringContainsString('UTH STATUS', $html);
        $this->assertFalse(str_contains($html, 'UTC STATUS'));
        $this->assertStringContainsString('/admin/index.php#tab-fifo-incidents', $html);
        $this->assertStringContainsString('/admin/index.php#tab-ai-assistant', $html);
        $this->assertStringContainsString('/api/ai_chat.php', $html);
    }
}
